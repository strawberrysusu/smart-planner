package com.planner.notification;

import java.time.Clock;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "planner.reminders.enabled", havingValue = "true", matchIfMissing = true)
public class ReminderJob {

    private static final Logger log = LoggerFactory.getLogger(ReminderJob.class);

    private final ReminderService reminderService;
    private final TaskReminderService taskReminderService;
    private final Clock clock;

    public ReminderJob(ReminderService reminderService, TaskReminderService taskReminderService, Clock clock) {
        this.reminderService = reminderService;
        this.taskReminderService = taskReminderService;
        this.clock = clock;
    }

    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void run() {
        LocalDateTime now = LocalDateTime.now(clock);
        try {
            reminderService.sendDueReminders(now);
        } catch (RuntimeException e) {
            log.warn("일정 알림을 처리하지 못했습니다.", e);
        }
        try {
            taskReminderService.sendDueTaskReminders(now);
        } catch (RuntimeException e) {
            log.warn("할 일 마감 알림을 처리하지 못했습니다.", e);
        }
    }

}
