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

// 회원에게 보여 줄 알림 하나 (notifications 표의 한 줄). 예: "10분 뒤 일정: 12월 9일 14:00 치과".
// 종 버튼을 누르면 내 알림이 최근 것부터 보인다. 회원 번호로 빨리 찾도록 색인을 걸었다.
// idx_notifications_user_read 는 종 버튼이 1분마다 묻는 "안 읽은 알림 수"(회원 번호 + 읽은 시각이 빈 것)를 색인만 보고 세게 한다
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

    // 누구의 알림인지
    @Column(nullable = false)
    private Long userId;

    // 어느 일정의 알림인지. 휴지통에서는 이력을 숨기고 복원 시 다시 보여 준다. 영구 삭제 시 함께 지운다.
    private Long scheduleId;

    // Nullable for pre-upgrade inbox rows. Both delivery paths use the same durable receipt.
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

    // 화면과 메일에 보여 줄 문장
    @Column(nullable = false, length = 200)
    private String message;

    // 알림을 만든 시각 (한국 시간)
    @Column(nullable = false)
    private LocalDateTime createdAt;

    // 읽은 시각. 비어 있으면(null) 아직 안 읽은 알림이다
    private LocalDateTime readAt;

    protected Notification() {
    }

    public Notification(Long userId, Long scheduleId, String message, LocalDateTime createdAt) {
        this.userId = userId;
        this.scheduleId = scheduleId;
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
