package com.planner.activity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

// 소유자의 중요한 변경만 짧게 기록한다. 비밀번호·토큰·다른 회원 자료는 넣지 않는다.
@Entity
@Table(name = "activity_logs", indexes = {
        @Index(name = "idx_activity_user_id", columnList = "user_id, id"),
        @Index(name = "idx_activity_created", columnList = "created_at, id") })
public class ActivityLog {

    public static final int SUMMARY_MAX = 200;
    public static final int ENTITY_ID_MAX = 64;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ActivityCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ActivityAction action;

    @Column(name = "entity_id", length = ENTITY_ID_MAX)
    private String entityId;

    @Column(nullable = false, length = SUMMARY_MAX)
    private String summary;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected ActivityLog() {
    }

    public ActivityLog(Long userId, ActivityCategory category, ActivityAction action, String entityId, String summary,
            LocalDateTime createdAt) {
        this.userId = userId;
        this.category = category;
        this.action = action;
        this.entityId = entityId;
        this.summary = summary;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public ActivityCategory getCategory() {
        return category;
    }

    public ActivityAction getAction() {
        return action;
    }

    public String getEntityId() {
        return entityId;
    }

    public String getSummary() {
        return summary;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

}
