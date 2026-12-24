package com.planner.notification;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.planner.calendar.ScheduleRepository;
import com.planner.notification.Notification.MailState;
import com.planner.task.TaskRepository;
import com.planner.user.UserRepository;

@Service
class ReminderDeliveryService {
    private static final Logger log = LoggerFactory.getLogger(ReminderDeliveryService.class);
    private final NotificationRepository notifications;
    private final UserRepository users;
    private final ScheduleRepository schedules;
    private final ExtraReminderRepository extras;
    private final TaskRepository tasks;
    private final ReminderMailer mailer;
    private final TransactionTemplate transaction;
    private final Clock clock;

    ReminderDeliveryService(NotificationRepository notifications, UserRepository users, ScheduleRepository schedules,
            ExtraReminderRepository extras, TaskRepository tasks, ReminderMailer mailer,
            TransactionTemplate transaction, Clock clock) {
        this.notifications = notifications;
        this.users = users;
        this.schedules = schedules;
        this.extras = extras;
        this.tasks = tasks;
        this.mailer = mailer;
        this.transaction = transaction;
        this.clock = clock;
    }

    Notification save(Notification item, LocalDate taskDueDate) {
        var user = users.findById(item.getUserId()).orElse(null);
        if (user == null || user.isDeletionPending()) return null;
        if (mailer.remindersEnabled() && user.isEmailNotify()) {
            item.queueMail(taskDueDate);
        }
        return notifications.save(item);
    }

    void sendDue(LocalDateTime now) {
        if (!mailer.isAvailable()) return;
        for (int round = 0; round < 50; round++) {
            var ids = notifications.dueMail(now, PageRequest.of(0, 200));
            for (Long id : ids) process(id, now);
            if (ids.size() < 200) break;
        }
    }

    private void process(Long id, LocalDateTime now) {
        try {
            Notification item = transaction.execute(status -> notifications.lockMail(id)
                    .filter(n -> n.claim(currentTime(now))).orElse(null));
            if (item == null) return;
            MailState result = send(item, currentTime(now));
            transaction.executeWithoutResult(status -> notifications.lockMail(id)
                    .ifPresent(n -> n.finish(item.mailAttempts(), result, currentTime(now))));
        } catch (RuntimeException failure) {
            log.warn("알림 메일 처리 실패 id={} type={}", id, failure.getClass().getSimpleName());
        }
    }

    private LocalDateTime currentTime(LocalDateTime tick) {
        LocalDateTime now = LocalDateTime.now(clock);
        return now.isAfter(tick) ? now : tick;
    }

    private MailState send(Notification item, LocalDateTime now) {
        var user = users.findById(item.getUserId()).orElse(null);
        if (user == null || user.isDeletionPending() || !user.isEmailNotify()
                || !stillDue(item, now, user.zone())) return MailState.CANCELLED;
        try {
            if (item.getTaskId() == null) {
                mailer.send(user.getEmail(), item.getMessage());
            } else {
                mailer.send(user.getEmail(), "[스마트 플래너] 할 일 마감 알림", item.getMessage());
            }
            return MailState.SENT;
        } catch (RuntimeException failure) {
            log.warn("알림 메일 발송 실패 id={} attempt={} type={}", item.getId(), item.mailAttempts(),
                    failure.getClass().getSimpleName());
            return MailState.RETRY;
        }
    }

    private boolean stillDue(Notification item, LocalDateTime now, java.time.ZoneId zone) {
        if (item.getTaskId() != null) {
            return now.atZone(com.planner.config.TimeConfig.ZONE).withZoneSameInstant(zone).toLocalDate()
                    .equals(item.getCreatedAt().atZone(com.planner.config.TimeConfig.ZONE).withZoneSameInstant(zone).toLocalDate())
                    && tasks.findById(item.getTaskId()).filter(t -> t.getUserId().equals(item.getUserId())
                            && !t.isCompleted() && t.getArchivedAt() == null
                            && item.mailTaskDueDate().equals(t.getDueDate())).isPresent();
        }
        var schedule = schedules.findByIdAndUserId(item.getScheduleId(), item.getUserId()).orElse(null);
        return schedule != null && schedule.reminderActive(item.leadMinutes(), now) && schedule.getStartAt().equals(item.occurrence())
                && (Integer.valueOf(item.leadMinutes()).equals(schedule.getRemindMinutes())
                    || extras.findByScheduleIdAndMinutes(schedule.getId(), item.leadMinutes())
                            .filter(rule -> !rule.skipped(schedule)).isPresent());
    }
}
