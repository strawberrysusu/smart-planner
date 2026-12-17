package com.planner.account;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 회원 행을 실제로 지운 뒤에도 남겨 두는 최소 감사 기록. 이메일·닉네임·비밀번호는 넣지 않는다.
@Entity
@Table(name = "account_deletions",
        uniqueConstraints = @UniqueConstraint(name = "uk_account_deletions_user", columnNames = "user_id"),
        indexes = @Index(name = "idx_account_deletions_due", columnList = "completed_at, scheduled_for, id"))
public class AccountDeletion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "scheduled_for", nullable = false)
    private LocalDateTime scheduledFor;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    protected AccountDeletion() {
    }

    public AccountDeletion(Long userId, LocalDateTime requestedAt, LocalDateTime scheduledFor) {
        this.userId = userId;
        this.requestedAt = requestedAt;
        this.scheduledFor = scheduledFor;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public LocalDateTime getRequestedAt() {
        return requestedAt;
    }

    public LocalDateTime getScheduledFor() {
        return scheduledFor;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public boolean isCompleted() {
        return completedAt != null;
    }

    public void complete(LocalDateTime now) {
        if (completedAt == null) {
            completedAt = now;
        }
    }

}
