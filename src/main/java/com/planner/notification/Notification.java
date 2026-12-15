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
        @Index(name = "idx_notifications_user", columnList = "user_id, id"),
        @Index(name = "idx_notifications_user_read", columnList = "user_id, read_at") },
        uniqueConstraints = @UniqueConstraint(name = "uk_notification_occurrence_lead",
                columnNames = {"schedule_id", "occurrence_date", "occurrence_time", "lead_minutes"}))
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    private Long scheduleId;

    private LocalDate occurrenceDate;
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
