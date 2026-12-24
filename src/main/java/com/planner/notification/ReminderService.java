package com.planner.notification;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.planner.user.UserRepository;
import com.planner.config.TimeConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;

@Service
public class ReminderService {

    private static final DateTimeFormatter SCHEDULE_TIME = DateTimeFormatter.ofPattern("M월 d일 HH:mm", Locale.ROOT);

    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);

    static final int BATCH_SIZE = 200;
    private static final int MAX_ROUNDS = 50;

    private final ScheduleRepository scheduleRepository;
    private final NotificationRepository notificationRepository;
    private final ReminderDeliveryService delivery;
    private final ExtraReminderRepository extras;
    private final TransactionTemplate transaction;

    private final UserRepository users;

    public ReminderService(UserRepository users, ScheduleRepository scheduleRepository, NotificationRepository notificationRepository,
            ReminderDeliveryService delivery, TransactionTemplate transaction,
            ExtraReminderRepository extras) {
        this.users = users;
        this.extras = extras;
        this.scheduleRepository = scheduleRepository;
        this.notificationRepository = notificationRepository;
        this.delivery = delivery;
        this.transaction = transaction;
    }

    public int sendDueReminders(LocalDateTime now) {
        int skipped = scheduleRepository.markStartedAsReminded(now, now.toLocalDate(), now.toLocalTime());
        if (skipped > 0) {
            log.info("이미 시작한 일정의 알림 {}개는 알리지 않고 처리했습니다.", skipped);
        }

        int created = 0;
        Set<Long> seen = new HashSet<>();
        for (int round = 0; round < MAX_ROUNDS; round++) {
            List<Schedule> due = scheduleRepository.findDueReminders(now, PageRequest.of(0, BATCH_SIZE));
            List<Schedule> fresh = due.stream().filter(schedule -> seen.add(schedule.getId())).toList();
            if (fresh.isEmpty()) {
                break;
            }
            for (Schedule schedule : fresh) {
                try {
                    Notification one = remindOne(schedule, now);
                    if (one != null) {
                        created++;
                    }
                } catch (RuntimeException e) {
                    log.warn("일정 {}번의 알림을 처리하지 못했습니다.", schedule.getId(), e);
                }
            }
            if (due.size() < BATCH_SIZE) {
                break;
            }
        }
        created += collectExtraReminders(now);
        if (created > 0) {
            log.info("알림 {}개를 만들었습니다.", created);
        }

        delivery.sendDue(now);
        return created;
    }

    // 후보 조회 뒤 탈퇴를 신청한 회원의 알림까지 발송 완료로 처리하지 않도록 회원부터 잠근다.
    private Schedule lockActiveSchedule(Long userId, Long scheduleId) {
        return users.findByIdForUpdate(userId)
                .filter(user -> !user.isDeletionPending())
                .flatMap(user -> scheduleRepository.findByIdAndUserIdForUpdate(scheduleId, userId))
                .orElse(null);
    }

    private Notification remindOne(Schedule schedule, LocalDateTime now) {
        return transaction.execute(status -> {
            Schedule current = lockActiveSchedule(schedule.getUserId(), schedule.getId());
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

    private int collectExtraReminders(LocalDateTime now) {
        int created = 0;
        for (int minutes : Schedule.REMIND_CHOICES) {
            LocalDateTime until = minutes == Schedule.MIDNIGHT ? now : now.plusMinutes(minutes);
            long after = 0;
            for (int round = 0; round < MAX_ROUNDS; round++) {
                var batch = extras.candidates(minutes, after, now.toLocalDate(), now.toLocalTime(),
                        until.toLocalDate(), until.toLocalTime(), PageRequest.of(0, BATCH_SIZE));
                for (var item : batch) {
                    after = item.getId();
                    try {
                        Notification one = transaction.execute(status -> {
                            Schedule current = lockActiveSchedule(item.getUserId(), item.getScheduleId());
                            if (current == null || Integer.valueOf(minutes).equals(current.getRemindMinutes())
                                    || current.reminderTime(minutes).isAfter(now)
                                    || !extras.findByScheduleIdAndMinutes(current.getId(), minutes)
                                            .map(rule -> !rule.skipped(current)).orElse(false)) {
                                return null;
                            }
                            return record(current, minutes, now, true);
                        });
                        if (one != null) created++;
                    } catch (RuntimeException e) {
                        log.warn("일정 {}번의 추가 알림을 처리하지 못했습니다.", item.getScheduleId(), e);
                    }
                }
                if (batch.size() < BATCH_SIZE) break;
            }
        }
        return created;
    }

    private Notification record(Schedule current, int minutes, LocalDateTime now, boolean extra) {
        if (!current.reminderActive(minutes, now) || notificationRepository
                .existsByScheduleIdAndOccurrenceDateAndOccurrenceTimeAndLeadMinutes(current.getId(),
                        current.getScheduleDate(), current.getStartTime(), minutes)) {
            return null;
        }
        String message = messageOf(current);
        if (extra && minutes != Schedule.MIDNIGHT) {
            String lead = minutes == 1440 ? "하루" : minutes == 60 ? "1시간" : minutes + "분";
            message += " (" + lead + " 전 알림)";
        }
        return delivery.save(Notification.reminder(current, minutes, message, now), null);
    }

    private String messageOf(Schedule schedule) {
        if (schedule.isAllDay()) {
            // 종일 일정은 시각이 없으므로 회원 시간대로 옮기지 않고 정해 둔 날짜를 그대로 쓴다
            return "일정 알림 · " + schedule.getScheduleDate().getMonthValue() + "월 "
                    + schedule.getScheduleDate().getDayOfMonth() + "일 종일 " + schedule.getTitle();
        }
        var zone = users.findById(schedule.getUserId()).orElseThrow().zone();
        return "일정 알림 · " + schedule.getStartAt().atZone(TimeConfig.ZONE).withZoneSameInstant(zone).format(SCHEDULE_TIME) + " " + schedule.getTitle();
    }

}
