package com.planner.notification;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.planner.user.UserRepository;
import com.planner.config.TimeConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.planner.task.Task;
import com.planner.task.TaskRepository;

@Service
public class TaskReminderService {

    private static final Logger log = LoggerFactory.getLogger(TaskReminderService.class);

    static final int BATCH_SIZE = 200;
    private static final int MAX_ROUNDS = 50;
    static final LocalTime REMIND_FROM = LocalTime.of(9, 0);
    private static final int MESSAGE_MAX = 200;

    private final TaskRepository taskRepository;
    private final ReminderDeliveryService delivery;
    private final TransactionTemplate transaction;

    private final UserRepository users;

    public TaskReminderService(UserRepository users, TaskRepository taskRepository,
            ReminderDeliveryService delivery, TransactionTemplate transaction) {
        this.users = users;
        this.taskRepository = taskRepository;
        this.delivery = delivery;
        this.transaction = transaction;
    }

    public int sendDueTaskReminders(LocalDateTime now) {
        int count = 0;
        for (String zone : users.reminderZones()) {
            var local = now.atZone(TimeConfig.ZONE).withZoneSameInstant(java.time.ZoneId.of(zone));
            count += collect(now, zone, local.toLocalDateTime());
        }
        delivery.sendDue(now);
        return count;
    }

    private int collect(LocalDateTime tick, String zone, LocalDateTime now) {
        if (now.toLocalTime().isBefore(REMIND_FROM)) {
            return 0;
        }
        LocalDate today = now.toLocalDate();
        LocalDate from = today.minusDays(Task.OVERDUE_DAYS);
        LocalDate to = today.plusDays(Task.SOON_DAYS);

        int created = 0;
        Set<Long> seen = new HashSet<>();
        for (int round = 0; round < MAX_ROUNDS; round++) {
            List<Task> due = taskRepository.findDueTaskReminders(zone, today, from, to,
                    PageRequest.of(0, BATCH_SIZE));
            List<Task> fresh = due.stream().filter(task -> seen.add(task.getId())).toList();
            if (fresh.isEmpty()) {
                break;
            }
            for (Task task : fresh) {
                try {
                    Notification one = remindOne(task, tick, today, zone);
                    if (one != null) {
                        created++;
                    }
                } catch (RuntimeException e) {
                    log.warn("할 일 {}번의 마감 알림을 처리하지 못했습니다.", task.getId(), e);
                }
            }
            if (due.size() < BATCH_SIZE) {
                break;
            }
        }
        if (created > 0) {
            log.info("할 일 마감 알림 {}개를 만들었습니다.", created);
        }

        return created;
    }

    private Notification remindOne(Task task, LocalDateTime now, LocalDate today, String zone) {
        return transaction.execute(status -> {
            // 후보 조회 뒤 탈퇴를 신청한 회원의 알림을 보낸 것으로 표시하면 복구한 뒤에도 다시 오지 않는다.
            if (users.findByIdForUpdate(task.getUserId())
                    .filter(u -> !u.isDeletionPending() && u.zone().getId().equals(zone)).isEmpty()) return null;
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
            return delivery.save(new Notification(current.getUserId(), null, current.getId(), message, now),
                    current.getDueDate());
        });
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
