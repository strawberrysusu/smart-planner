package com.planner.spoon;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 고치거나 지우지 않는 기록. 잔액은 저장하지 않고 이번 달 합으로 구해 달이 바뀌면 0이 된다.
// source_key는 회원마다 유일해 중복 지급·차감을 막는다. 종류는 운영 DB 열 변경 없이 늘리도록 문자열이다.
@Entity
@Table(name = "spoon_entries", indexes = {
        @Index(name = "idx_spoon_entries_month", columnList = "user_id, month_key, kind"),
        @Index(name = "idx_spoon_entries_week", columnList = "user_id, week_start, kind") },
        uniqueConstraints = @UniqueConstraint(name = "uk_spoon_entries_source", columnNames = { "user_id",
                "source_key" }))
public class SpoonEntry {

    public static final String EARN = "EARN";
    public static final String SPEND = "SPEND";
    public static final int SOURCE_KEY_MAX = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 10)
    private String kind;

    @Column(nullable = false)
    private int amount;

    // 한도 적용 전 값. 쓴 기록에서는 가격
    @Column(name = "requested_amount", nullable = false)
    private int requestedAmount;

    @Column(name = "source_key", nullable = false, length = SOURCE_KEY_MAX)
    private String sourceKey;

    @Column(name = "month_key", nullable = false, length = 7)
    private String monthKey;

    @Column(name = "week_start", nullable = false)
    private LocalDate weekStart;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected SpoonEntry() {
    }

    private SpoonEntry(Long userId, String kind, int amount, int requestedAmount, String sourceKey,
            LocalDateTime now) {
        this.userId = userId;
        this.kind = kind;
        this.amount = amount;
        this.requestedAmount = requestedAmount;
        this.sourceKey = sourceKey;
        this.monthKey = SpoonPolicy.monthKey(now.toLocalDate());
        this.weekStart = SpoonPolicy.weekStart(now.toLocalDate());
        this.createdAt = now;
    }

    static SpoonEntry earned(Long userId, int granted, int reward, String sourceKey, LocalDateTime now) {
        return new SpoonEntry(userId, EARN, granted, reward, sourceKey, now);
    }

    static SpoonEntry spent(Long userId, int price, String sourceKey, LocalDateTime now) {
        return new SpoonEntry(userId, SPEND, -price, price, sourceKey, now);
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getKind() {
        return kind;
    }

    public int getAmount() {
        return amount;
    }

    public int getRequestedAmount() {
        return requestedAmount;
    }

    public String getSourceKey() {
        return sourceKey;
    }

    public String getMonthKey() {
        return monthKey;
    }

    public LocalDate getWeekStart() {
        return weekStart;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

}
