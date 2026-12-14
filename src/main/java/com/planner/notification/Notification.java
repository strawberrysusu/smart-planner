package com.planner.notification;

import java.time.LocalDateTime;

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
        @Index(name = "idx_notifications_user_read", columnList = "user_id, read_at") })
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 누구의 알림인지
    @Column(nullable = false)
    private Long userId;

    // 어느 일정의 알림인지. 일정이 지워져도 알림은 남는다
    private Long scheduleId;

    // 어느 할 일의 마감 알림인지. 일정 알림이면 비어 있다(null). 할 일이 지워져도 알림은 남는다
    private Long taskId;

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
