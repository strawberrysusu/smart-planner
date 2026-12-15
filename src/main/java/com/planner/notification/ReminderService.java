package com.planner.notification;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.user.User;
import com.planner.user.UserRepository;

@Service
public class ReminderService {

    private static final DateTimeFormatter SCHEDULE_TIME = DateTimeFormatter.ofPattern("M월 d일 HH:mm", Locale.ROOT);

    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);

    static final int BATCH_SIZE = 200;
    private static final int MAX_ROUNDS = 50;

    private final ScheduleRepository scheduleRepository;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final ReminderMailer mailer;
    private final ExtraReminderRepository extras;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public ReminderService(ScheduleRepository scheduleRepository, NotificationRepository notificationRepository,
            UserRepository userRepository, ReminderMailer mailer, TransactionTemplate transaction, Clock clock,
            ExtraReminderRepository extras) {
        this.extras = extras;
        this.scheduleRepository = scheduleRepository;
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.mailer = mailer;
        this.transaction = transaction;
        this.clock = clock;
    }

    private record Created(Long userId, Long scheduleId, int lead, String message, LocalDateTime startAt) {
    }

    public int sendDueReminders(LocalDateTime now) {
        int skipped = scheduleRepository.markStartedAsReminded(now, now.toLocalDate(), now.toLocalTime());
        if (skipped > 0) {
            log.info("이미 시작한 일정의 알림 {}개는 알리지 않고 처리했습니다.", skipped);
        }

        List<Created> created = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (int round = 0; round < MAX_ROUNDS; round++) {
            List<Schedule> due = scheduleRepository.findDueReminders(now, PageRequest.of(0, BATCH_SIZE));
            List<Schedule> fresh = due.stream().filter(schedule -> seen.add(schedule.getId())).toList();
            if (fresh.isEmpty()) {
                break;
            }
            for (Schedule schedule : fresh) {
                try {
                    Created one = remindOne(schedule, now);
                    if (one != null) {
                        created.add(one);
                    }
                } catch (RuntimeException e) {
                    log.warn("일정 {}번의 알림을 처리하지 못했습니다.", schedule.getId(), e);
                }
            }
            if (due.size() < BATCH_SIZE) {
                break;
            }
        }
        collectExtraReminders(now, created);
        if (!created.isEmpty()) {
            log.info("알림 {}개를 만들었습니다.", created.size());
        }

        for (Created one : created) {
            sendMail(one, now);
        }
        return created.size();
    }

    private Created remindOne(Schedule schedule, LocalDateTime now) {
        return transaction.execute(status -> {
            Schedule current = scheduleRepository.findByIdAndUserIdForUpdate(schedule.getId(), schedule.getUserId())
                    .orElse(null);
            if (current == null || current.getRemindedAt() != null || current.getRemindMinutes() == null
                    || !schedule.getRemindAt().equals(current.getRemindAt())) {
                return null;
            }
            if (scheduleRepository.markReminded(schedule.getId(), schedule.getRemindAt(), now) == 0) {
                return null;
            }
            return record(current, current.getRemindMinutes(), now, false);
        });
    }

    private void collectExtraReminders(LocalDateTime now, List<Created> created) {
        for (int minutes : Schedule.REMIND_CHOICES) {
            LocalDateTime until = now.plusMinutes(minutes);
            long after = 0;
            for (int round = 0; round < MAX_ROUNDS; round++) {
                var batch = extras.candidates(minutes, after, now.toLocalDate(), now.toLocalTime(),
                        until.toLocalDate(), until.toLocalTime(), PageRequest.of(0, BATCH_SIZE));
                for (var item : batch) {
                    after = item.getId();
                    try {
                        Created one = transaction.execute(status -> {
                            Schedule current = scheduleRepository.findByIdAndUserIdForUpdate(
                                    item.getScheduleId(), item.getUserId()).orElse(null);
                            if (current == null || Integer.valueOf(minutes).equals(current.getRemindMinutes())
                                    || current.getStartAt().minusMinutes(minutes).isAfter(now)
                                    || !extras.findByScheduleIdAndMinutes(current.getId(), minutes)
                                            .map(rule -> !rule.skipped(current)).orElse(false)) {
                                return null;
                            }
                            return record(current, minutes, now, true);
                        });
                        if (one != null) created.add(one);
                    } catch (RuntimeException e) {
                        log.warn("일정 {}번의 추가 알림을 처리하지 못했습니다.", item.getScheduleId(), e);
                    }
                }
                if (batch.size() < BATCH_SIZE) break;
            }
        }
    }

    private Created record(Schedule current, int minutes, LocalDateTime now, boolean extra) {
        if (!now.isBefore(current.getStartAt()) || notificationRepository
                .existsByScheduleIdAndOccurrenceDateAndOccurrenceTimeAndLeadMinutes(current.getId(),
                        current.getScheduleDate(), current.getStartTime(), minutes)) {
            return null;
        }
        String message = messageOf(current);
        if (extra) {
            String lead = minutes == 1440 ? "하루" : minutes == 60 ? "1시간" : minutes + "분";
            message += " (" + lead + " 전 알림)";
        }
        notificationRepository.save(Notification.reminder(current, minutes, message, now));
        return new Created(current.getUserId(), current.getId(), minutes, message, current.getStartAt());
    }

    private void sendMail(Created one, LocalDateTime now) {
        if (!mailer.isAvailable()) {
            return;
        }
        LocalDateTime sendingAt = LocalDateTime.now(clock);
        if (sendingAt.isBefore(now)) {
            sendingAt = now;
        }
        if (!sendingAt.isBefore(one.startAt())) {
            log.info("회원 {}번의 일정이 이미 시작해서 알림 메일은 보내지 않았습니다.", one.userId());
            return;
        }
        User user = userRepository.findById(one.userId()).orElse(null);
        if (user == null || !user.isEmailNotify()) {
            return;
        }
        Schedule current = scheduleRepository.findByIdAndUserId(one.scheduleId(), one.userId()).orElse(null);
        if (current == null || !current.getStartAt().equals(one.startAt())
                || (!Integer.valueOf(one.lead()).equals(current.getRemindMinutes())
                    && !extras.existsByScheduleIdAndMinutes(current.getId(), one.lead()))) {
            return;
        }
        try {
            mailer.send(user.getEmail(), one.message());
        } catch (MailException e) {
            log.warn("회원 {}번에게 알림 메일을 보내지 못했습니다: {}", one.userId(), e.getMessage());
        }
    }

    private static String messageOf(Schedule schedule) {
        return "일정 알림 · " + schedule.getStartAt().format(SCHEDULE_TIME) + " " + schedule.getTitle();
    }

}
