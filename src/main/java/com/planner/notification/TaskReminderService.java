package com.planner.notification;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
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

import com.planner.task.Task;
import com.planner.task.TaskRepository;
import com.planner.user.User;
import com.planner.user.UserRepository;

// 마감이 가까운 할 일을 찾아 알림을 만드는 곳. ReminderJob 이 1분마다 일정 알림과 함께 부른다.
//
// 일정 알림(ReminderService)과 같은 생각으로 만들었다.
// - 할 일 하나는 마감 단계마다 한 번만 알린다. 단계는 "곧 마감(D-3 ~ D-1)", "오늘(D-DAY)", "지남(D+1 이후)" 셋이다.
//   task.reminded_tone 에 마지막으로 알린 단계를 적고, 단계가 달라졌을 때만 알린다.
//   그래서 D-3 에 한 번, D-DAY 에 한 번, 하루 지났을 때 한 번 알린다 (매일 같은 말이 쏟아지지 않는다).
// - 마감일이 바뀌면 Task.update 가 표시를 지워서 새 날짜에 다시 알린다.
// - 이미 지난 지 7일이 넘은 할 일은 알리지 않는다 (Task.toneOf).
// - 아침 9시 전에는 알리지 않는다. 새벽에 알림이 몰리지 않게 하려는 것이다.
// - 화면 안 알림을 DB에 모두 저장한 다음에 메일을 보낸다. 메일이 실패해도 화면 안 알림은 남는다.
@Service
public class TaskReminderService {

    private static final Logger log = LoggerFactory.getLogger(TaskReminderService.class);

    // 한 번에 읽어 오는 할 일 수. 더 있으면 같은 차례 안에서 이어서 읽는다
    static final int BATCH_SIZE = 200;
    // 한 차례에 읽는 최대 횟수 (200 x 50 = 1만 개). 끝없이 도는 일을 막는 안전장치다
    private static final int MAX_ROUNDS = 50;
    // 이 시각 전에는 마감 알림을 만들지 않는다 (한국 시간)
    static final LocalTime REMIND_FROM = LocalTime.of(9, 0);
    // 알림 문장의 최대 길이 (notifications.message 열과 같다)
    private static final int MESSAGE_MAX = 200;
    private static final String MAIL_SUBJECT = "[스마트 플래너] 할 일 마감 알림";

    private final TaskRepository taskRepository;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final ReminderMailer mailer;
    private final TransactionTemplate transaction;

    public TaskReminderService(TaskRepository taskRepository, NotificationRepository notificationRepository,
            UserRepository userRepository, ReminderMailer mailer, TransactionTemplate transaction) {
        this.taskRepository = taskRepository;
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.mailer = mailer;
        this.transaction = transaction;
    }

    // 알림 하나를 만든 결과. 메일을 보낼 때 쓴다
    private record Created(Long userId, String message) {
    }

    // now 를 "지금"으로 보고, 마감이 가까운 할 일의 알림을 처리한다. 새로 만든 알림 수를 돌려준다.
    // 테스트는 now 에 정해 둔 시각을 넣어서 부른다
    public int sendDueTaskReminders(LocalDateTime now) {
        // 아침 9시 전에는 조용히 지나간다. 9시가 지나면 그날 몫을 한 번 알린다
        if (now.toLocalTime().isBefore(REMIND_FROM)) {
            return 0;
        }
        LocalDate today = now.toLocalDate();
        LocalDate from = today.minusDays(Task.OVERDUE_DAYS);
        LocalDate to = today.plusDays(Task.SOON_DAYS);

        // 1. 알릴 때가 된 할 일을 이번 차례에 모두 처리한다 (200개씩 여러 번 읽는다). 화면 안 알림부터 전부 만든다
        List<Created> created = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (int round = 0; round < MAX_ROUNDS; round++) {
            List<Task> due = taskRepository.findDueTaskReminders(today, from, to,
                    PageRequest.of(0, BATCH_SIZE));
            // 처리하다 오류가 난 할 일은 표시가 남지 않아 다시 읽히므로, 이번 차례에 이미 본 것은 건너뛴다
            List<Task> fresh = due.stream().filter(task -> seen.add(task.getId())).toList();
            if (fresh.isEmpty()) {
                break;
            }
            for (Task task : fresh) {
                try {
                    Created one = remindOne(task, now);
                    if (one != null) {
                        created.add(one);
                    }
                } catch (RuntimeException e) {
                    // 한 할 일에서 문제가 생겨도 나머지 할 일은 계속 처리한다
                    log.warn("할 일 {}번의 마감 알림을 처리하지 못했습니다.", task.getId(), e);
                }
            }
            if (due.size() < BATCH_SIZE) {
                break;
            }
        }
        if (!created.isEmpty()) {
            log.info("할 일 마감 알림 {}개를 만들었습니다.", created.size());
        }

        // 2. 그다음 메일을 보낸다
        for (Created one : created) {
            sendMail(one);
        }
        return created.size();
    }

    // 할 일 하나를 처리한다. 알림을 새로 만들었으면 그 내용을, 아니면 null 을 돌려준다
    private Created remindOne(Task task, LocalDateTime now) {
        return transaction.execute(status -> {
            LocalDate today = now.toLocalDate();
            String tone = Task.toneOf(task.getDueDate(), today);
            if (tone == null) {
                return null;
            }
            // 표시를 남기는 데 성공한 쪽(1)만 다음으로 간다. 0이면 다른 쪽이 이미 처리했거나 마감일이 바뀐 것이다
            if (taskRepository.markReminded(task.getId(), tone) == 0) {
                return null;
            }
            // 표시를 남긴 뒤 할 일을 다시 읽는다. 처음 목록을 읽은 뒤 제목을 고쳤어도 지금 제목으로 알린다
            Task current = taskRepository.findById(task.getId()).orElse(null);
            if (current == null || current.isCompleted() || !tone.equals(Task.toneOf(current.getDueDate(), today))) {
                return null;
            }
            String message = messageOf(current, today);
            if (message.codePointCount(0, message.length()) > MESSAGE_MAX) {
                int end = message.offsetByCodePoints(0, MESSAGE_MAX - 1);
                message = message.substring(0, end) + "…";
            }
            notificationRepository.save(new Notification(current.getUserId(), null, current.getId(), message, now));
            return new Created(current.getUserId(), message);
        });
    }

    // 회원이 이메일 알림을 켰고 서버가 메일을 보낼 수 있으면 메일도 보낸다
    private void sendMail(Created one) {
        if (!mailer.isAvailable()) {
            return;
        }
        User user = userRepository.findById(one.userId()).orElse(null);
        if (user == null || !user.isEmailNotify()) {
            return;
        }
        try {
            mailer.send(user.getEmail(), MAIL_SUBJECT, one.message());
        } catch (MailException e) {
            log.warn("회원 {}번에게 할 일 마감 메일을 보내지 못했습니다: {}", one.userId(), e.getMessage());
        }
    }

    // 알림 문장. 예: "3일 뒤 마감: 12월 15일 제안서 정리", "2일 지난 마감: 12월 10일 보고서"
    static String messageOf(Task task, LocalDate today) {
        long days = ChronoUnit.DAYS.between(today, task.getDueDate());
        String when;
        if (days == 0) {
            when = "오늘 마감";
        } else if (days > 0) {
            when = days + "일 뒤 마감";
        } else {
            when = (-days) + "일 지난 마감";
        }
        return when + ": " + task.getDueDate().getMonthValue() + "월 " + task.getDueDate().getDayOfMonth() + "일 "
                + task.getTitle();
    }

}
