package com.planner.notification;

import java.time.Clock;
import java.time.LocalDateTime;

import com.planner.config.ApplicationMonitor;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "planner.reminders.enabled", havingValue = "true", matchIfMissing = true)
public class ReminderJob {

    private final ReminderService reminderService;
    private final TaskReminderService taskReminderService;
    private final Clock clock;
    private final DailySummaryService summaries;

    public ReminderJob(ReminderService reminderService, TaskReminderService taskReminderService, Clock clock, DailySummaryService summaries) {
        this.reminderService = reminderService;
        this.taskReminderService = taskReminderService;
        this.clock = clock;
        this.summaries = summaries;
    }

    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void run() {
        LocalDateTime now = LocalDateTime.now(clock);
        try {
            reminderService.sendDueReminders(now);
        } catch (RuntimeException e) {
            ApplicationMonitor.jobFailed("ReminderJob.schedule", e);
        }
        try {
            summaries.deliver(now);
        } catch (RuntimeException e) {
            ApplicationMonitor.jobFailed("ReminderJob.summary", e);
        }
        try {
            taskReminderService.sendDueTaskReminders(now);
        } catch (RuntimeException e) {
            ApplicationMonitor.jobFailed("ReminderJob.task", e);
        }
    }

}
