package com.planner.notification;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.LocalTime;
import jakarta.persistence.UniqueConstraint;
import com.planner.calendar.Schedule;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notification_mail_due", columnList = "mail_next_at, id"),
        @Index(name = "idx_notifications_user", columnList = "user_id, id"),
        @Index(name = "idx_notifications_user_read", columnList = "user_id, read_at"),
        @Index(name = "idx_notifications_created", columnList = "created_at, id"),
        @Index(name = "idx_notifications_task", columnList = "task_id, id") },
        uniqueConstraints = {
            @UniqueConstraint(name = "uk_daily_summary", columnNames = {"user_id", "summary_date"}),
            @UniqueConstraint(name = "uk_notification_occurrence_lead",
                columnNames = {"schedule_id", "occurrence_date", "occurrence_time", "lead_minutes"})})
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    private Long scheduleId;

    private LocalDate occurrenceDate;
    private LocalDate summaryDate;

    static Notification summary(Long userId, LocalDate day, LocalDateTime now) {
        var notice = new Notification(userId, null, day + " 일정 요약", now);
        notice.summaryDate = day;
        notice.occurrenceDate = day;
        return notice;
    }

    public LocalDate getSummaryDate() { return summaryDate; }
    private LocalTime occurrenceTime;
    private Integer leadMinutes;

    static Notification reminder(Schedule schedule, int lead, String text, LocalDateTime now) {
        Notification item = new Notification(schedule.getUserId(), schedule.getId(), text, now);
        item.occurrenceDate = schedule.getScheduleDate();
        item.occurrenceTime = schedule.getStartTime();
        item.leadMinutes = lead;
        return item;
    }

    @Column(nullable = false, length = 200)
    private String message;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime readAt;

    private static final int MAX_MAIL_ATTEMPTS = 5;

    enum MailState { PENDING, SENDING, RETRY, SENT, FAILED, CANCELLED }

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    private MailState mailState;
    private Integer mailAttempts;
    private LocalDateTime mailNextAt;
    private LocalDateTime mailSentAt;
    private LocalDate mailTaskDueDate;

    void queueMail(LocalDate taskDueDate) {
        mailTaskDueDate = taskDueDate;
        mailState = MailState.PENDING;
        mailAttempts = 0;
        mailNextAt = createdAt;
    }

    boolean claim(LocalDateTime now) {
        if (mailNextAt == null || mailNextAt.isAfter(now)) return false;
        if (mailAttempts >= MAX_MAIL_ATTEMPTS) {
            mailState = MailState.FAILED;
            mailNextAt = null;
            return false;
        }
        // 발송 중 서버가 종료되면 다음 작업자가 만료된 건을 회수한다.
        mailState = MailState.SENDING;
        mailNextAt = now.plusMinutes(5);
        mailAttempts++;
        return true;
    }

    void finish(int attempt, MailState result, LocalDateTime now) {
        if (mailState != MailState.SENDING || mailAttempts != attempt) return;
        mailNextAt = null;
        if (result == MailState.SENT) mailSentAt = now;
        if (result == MailState.RETRY) {
            if (attempt >= MAX_MAIL_ATTEMPTS) result = MailState.FAILED;
            else mailNextAt = now.plusMinutes(1L << (attempt - 1));
        }
        mailState = result;
    }

    MailState mailState() { return mailState; }
    int mailAttempts() { return mailAttempts; }
    LocalDate mailTaskDueDate() { return mailTaskDueDate; }
    LocalDateTime occurrence() { return occurrenceDate.atTime(occurrenceTime); }
    int leadMinutes() { return leadMinutes; }

    protected Notification() {
    }

    private Long taskId;

    public Notification(Long userId, Long scheduleId, String message, LocalDateTime createdAt) {
        this(userId, scheduleId, null, message, createdAt);
    }

    public Notification(Long userId, Long scheduleId, Long taskId, String message, LocalDateTime createdAt) {
        this.userId = userId;
        this.scheduleId = scheduleId;
        this.taskId = taskId;
        this.message = message;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getScheduleId() {
        return scheduleId;
    }

    public Long getTaskId() {
        return taskId;
    }

    public String getMessage() {
        return message;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getReadAt() {
        return readAt;
    }

}
