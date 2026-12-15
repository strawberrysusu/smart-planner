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

@Service
public class TaskReminderService {

    private static final Logger log = LoggerFactory.getLogger(TaskReminderService.class);

    static final int BATCH_SIZE = 200;
    private static final int MAX_ROUNDS = 50;
    static final LocalTime REMIND_FROM = LocalTime.of(9, 0);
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

    private record Created(Long userId, String message) {
    }

    public int sendDueTaskReminders(LocalDateTime now) {
        if (now.toLocalTime().isBefore(REMIND_FROM)) {
            return 0;
        }
        LocalDate today = now.toLocalDate();
        LocalDate from = today.minusDays(Task.OVERDUE_DAYS);
        LocalDate to = today.plusDays(Task.SOON_DAYS);

        List<Created> created = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (int round = 0; round < MAX_ROUNDS; round++) {
            List<Task> due = taskRepository.findDueTaskReminders(today, from, to,
                    PageRequest.of(0, BATCH_SIZE));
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

        for (Created one : created) {
            sendMail(one);
        }
        return created.size();
    }

    private Created remindOne(Task task, LocalDateTime now) {
        return transaction.execute(status -> {
            LocalDate today = now.toLocalDate();
            String tone = Task.toneOf(task.getDueDate(), today);
            if (tone == null) {
                return null;
            }
            if (taskRepository.markReminded(task.getId(), tone) == 0) {
                return null;
            }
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
