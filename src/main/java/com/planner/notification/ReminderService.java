package com.planner.notification;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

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
// - 일정 하나는 한 번만 알린다. 알림을 만들 때 일정 줄에 "처리했다"는 표시(reminded_at)를 같이 남기고,
//   표시가 없을 때만 남길 수 있게 해서, 작업이 두 번 겹치거나 서버를 다시 켜도 두 번 알리지 않는다
// - 서버가 꺼져 있다가 늦게 켜졌을 때: 일정이 아직 시작 전이면 늦게라도 알리고,
//   이미 시작 시각이 지났으면 알리지 않고 "처리했다"는 표시만 남긴다 (지난 일정 알림이 한꺼번에 쏟아지지 않게)
// - 메일은 이번 차례의 알림을 DB에 모두 저장한 다음에 보낸다. 메일이 실패해도 화면 안 알림은 남고, 메일을 다시 보내지는 않는다
// - 메일 한 통은 메일 서버가 느리면 몇 초씩 걸릴 수 있다. 그래서 메일마다 보내기 직전에 시계를 다시 보고,
//   그사이 일정이 이미 시작했으면 그 메일은 보내지 않는다 (화면 안 알림은 남는다)
@Service
public class ReminderService {

    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);

    // 한 번에 처리하는 일정 수. 더 많으면 1분 뒤 다음 차례에 이어서 처리한다
    private static final int BATCH_SIZE = 200;

    private final ScheduleRepository scheduleRepository;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final ReminderMailer mailer;
    // "이 안의 일은 전부 되거나 전부 안 된다"를 코드 안에서 직접 정할 때 쓰는 도구 (@Transactional 과 같은 일)
    private final TransactionTemplate transaction;
    // 메일을 보내기 직전에 "지금"을 다시 잴 때 쓰는 시계 (한국 시간)
    private final Clock clock;

    public ReminderService(ScheduleRepository scheduleRepository, NotificationRepository notificationRepository,
            UserRepository userRepository, ReminderMailer mailer, TransactionTemplate transaction, Clock clock) {
        this.scheduleRepository = scheduleRepository;
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.mailer = mailer;
        this.transaction = transaction;
        this.clock = clock;
    }

    // 알림 하나를 만든 결과. 메일을 보낼 때 쓴다 (startAt = 일정이 시작하는 시각)
    private record Created(Long userId, String message, LocalDateTime startAt) {
    }

    // now 를 "지금"으로 보고, 알릴 때가 된 일정들을 처리한다. 새로 만든 알림 수를 돌려준다.
    // 테스트는 now 에 정해 둔 시각을 넣어서 부른다
    public int sendDueReminders(LocalDateTime now) {
        // 1. 화면 안 알림부터 전부 만든다 (DB 일만 해서 금방 끝난다)
        List<Schedule> due = scheduleRepository.findDueReminders(now, PageRequest.of(0, BATCH_SIZE));
        List<Created> created = new ArrayList<>();
        for (Schedule schedule : due) {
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
            if (scheduleRepository.markReminded(schedule.getId(), schedule.getRemindAt(), now) == 0) {
                return null;
            }
            // 표시를 남긴 뒤 일정을 다시 읽는다. 처음 목록을 읽은 뒤 회원이 제목을 고쳤어도 지금 제목으로 알린다
            Schedule current = scheduleRepository.findById(schedule.getId()).orElse(null);
            // 이미 시작했으면 너무 늦은 것이다. 알림은 만들지 않고 표시만 남긴다
            if (current == null || !now.isBefore(current.getStartAt())) {
                return null;
            }
            String message = messageOf(current, now);
            notificationRepository.save(new Notification(current.getUserId(), current.getId(), message, now));
            return new Created(current.getUserId(), message, current.getStartAt());
        });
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
