package com.planner.notification;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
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

// 알릴 때가 된 일정을 찾아 알림을 만드는 곳. ReminderJob 이 1분마다 sendDueReminders 를 부른다.
//
// 정한 규칙
// - 기존 기본 알림은 한 번만 알린다. 알림을 만들 때 일정 줄에 "처리했다"는 표시(reminded_at)를 같이 남기고,
//   표시가 없을 때만 남길 수 있게 해서, 작업이 두 번 겹치거나 서버를 다시 켜도 두 번 알리지 않는다
// - 서버가 꺼져 있다가 늦게 켜졌을 때: 일정이 아직 시작 전이면 늦게라도 알리고,
//   이미 시작 시각이 지났으면 알리지 않고 "처리했다"는 표시만 남긴다 (지난 일정 알림이 한꺼번에 쏟아지지 않게).
//   이미 시작한 것은 한 문장으로 한꺼번에 표시하고, 알릴 때가 된 것은 한 차례 안에서 모두 처리한다 (밀린 줄 때문에 다른 알림이 늦지 않게)
// - 알릴 시각이 이미 지난 알림은 저장할 때 받지 않는다 (CalendarService). 그래서 평소에는 그 분에 할 알림만 쌓인다
// - 메일은 이번 차례의 알림을 DB에 모두 저장한 다음에 보낸다. 메일이 실패해도 화면 안 알림은 남고, 메일을 다시 보내지는 않는다
// - 메일 한 통은 메일 서버가 느리면 몇 초씩 걸릴 수 있다. 그래서 메일마다 보내기 직전에 시계를 다시 보고,
//   그사이 일정이 이미 시작했으면 그 메일은 보내지 않는다 (화면 안 알림은 남는다)
@Service
public class ReminderService {

    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);

    // 한 번에 읽어 오는 일정 수. 더 있으면 같은 차례 안에서 이어서 읽는다
    static final int BATCH_SIZE = 200;
    // 한 차례에 읽는 최대 횟수 (200 x 50 = 1만 개). 끝없이 도는 일을 막는 안전장치다
    private static final int MAX_ROUNDS = 50;

    private final ScheduleRepository scheduleRepository;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final ReminderMailer mailer;
    private final ExtraReminderRepository extras;
    // "이 안의 일은 전부 되거나 전부 안 된다"를 코드 안에서 직접 정할 때 쓰는 도구 (@Transactional 과 같은 일)
    private final TransactionTemplate transaction;
    // 메일을 보내기 직전에 "지금"을 다시 잴 때 쓰는 시계 (한국 시간)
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

    // 알림 하나를 만든 결과. 메일을 보낼 때 쓴다 (startAt = 일정이 시작하는 시각)
    private record Created(Long userId, Long scheduleId, int lead, String message, LocalDateTime startAt) {
    }

    // now 를 "지금"으로 보고, 알릴 때가 된 일정들을 처리한다. 새로 만든 알림 수를 돌려준다.
    // 테스트는 now 에 정해 둔 시각을 넣어서 부른다
    public int sendDueReminders(LocalDateTime now) {
        // 0. 이미 시작한 일정의 밀린 알림은 알리지 않고 한 문장으로 "처리했다"고 표시한다.
        //    예전에는 한 차례에 200개만, 알릴 시각이 이른 것부터 처리해서, 지난 알림이 쌓이면(일부러 많이 넣으면)
        //    작업이 그것만 처리하다가 다른 사람의 알림이 늦거나 시작 시각을 넘겨 빠졌다 (독립 리뷰 E3)
        int skipped = scheduleRepository.markStartedAsReminded(now, now.toLocalDate(), now.toLocalTime());
        if (skipped > 0) {
            log.info("이미 시작한 일정의 알림 {}개는 알리지 않고 처리했습니다.", skipped);
        }

        // 1. 알릴 때가 된 일정을 이번 차례에 모두 처리한다 (200개씩 여러 번 읽는다). 화면 안 알림부터 전부 만든다
        List<Created> created = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (int round = 0; round < MAX_ROUNDS; round++) {
            List<Schedule> due = scheduleRepository.findDueReminders(now, PageRequest.of(0, BATCH_SIZE));
            // 처리하다 오류가 난 일정은 표시가 남지 않아 다시 읽히므로, 이번 차례에 이미 본 것은 건너뛴다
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
                    // 한 일정에서 문제가 생겨도 나머지 일정은 계속 처리한다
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

        // 2. 그다음 메일을 보낸다
        for (Created one : created) {
            sendMail(one, now);
        }
        return created.size();
    }

    // 일정 하나를 처리한다. 알림을 새로 만들었으면 그 내용을, 아니면 null 을 돌려준다
    private Created remindOne(Schedule schedule, LocalDateTime now) {
        return transaction.execute(status -> {
            // 표시를 남기는 데 성공한 쪽(1)만 다음으로 간다. 0이면 다른 쪽이 이미 처리했거나 일정 시각이 바뀐 것이다.
            // 회원이 이 일정을 고치는 중이면(일정 줄 잠금) 그 일이 끝날 때까지 기다렸다가, 바뀐 뒤의 값으로 판단한다
            // The same parent-row lock serializes edit, trash, settings and both delivery paths.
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

    // Cursor paging does not skip rows as successful deliveries disappear from the candidate set.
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
        String message = messageOf(current, now);
        // During downtime two different deadlines can become overdue at once. Preserve the
        // configured lead so the bell distinguishes them from duplicate deliveries.
        if (extra && !now.isBefore(current.getStartAt().minusMinutes(minutes).plusMinutes(1))) {
            String lead = minutes == 1440 ? "하루" : minutes == 60 ? "1시간" : minutes + "분";
            message += " (" + lead + " 전 알림)";
        }
        notificationRepository.save(Notification.reminder(current, minutes, message, now));
        return new Created(current.getUserId(), current.getId(), minutes, message, current.getStartAt());
    }

    // 회원이 이메일 알림을 켰고 서버가 메일을 보낼 수 있으면 메일도 보낸다
    private void sendMail(Created one, LocalDateTime now) {
        if (!mailer.isAvailable()) {
            return;
        }
        // 보내기 직전에 시계를 다시 본다. 앞의 메일들이 오래 걸려서 그사이 일정이 시작했으면 이 메일은 보내지 않는다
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
        // Other messages in the batch can be slow. Don't email a now-deleted,
        // rescheduled or disabled reminder just because it was valid at collection time.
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

    // 알림 문장. 예: "10분 뒤 일정: 12월 9일 14:00 치과"
    // "몇 분 뒤"는 알림을 만드는 지금부터 일정 시작까지 남은 시간이다 (늦게 알릴 때도 맞는 말이 되게)
    static String messageOf(Schedule schedule, LocalDateTime now) {
        long seconds = Duration.between(now, schedule.getStartAt()).getSeconds();
        long minutes = (seconds + 59) / 60;
        return leftText(minutes) + " 일정: " + schedule.getScheduleDate().getMonthValue() + "월 "
                + schedule.getScheduleDate().getDayOfMonth() + "일 "
                + String.format("%02d:%02d", schedule.getStartTime().getHour(), schedule.getStartTime().getMinute())
                + " " + schedule.getTitle();
    }

    // 남은 분을 말로. 10 -> "10분 뒤", 90 -> "1시간 30분 뒤", 1440 -> "하루 뒤"
    static String leftText(long minutes) {
        if (minutes < 60) {
            return minutes + "분 뒤";
        }
        if (minutes >= 1440) {
            return "하루 뒤";
        }
        long hours = minutes / 60;
        long rest = minutes % 60;
        return rest == 0 ? hours + "시간 뒤" : hours + "시간 " + rest + "분 뒤";
    }

}
