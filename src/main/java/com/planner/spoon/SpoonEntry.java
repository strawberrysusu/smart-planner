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

// 스푼을 받거나 쓴 기록 한 줄 (spoon_entries 표). 한 번 적으면 고치거나 지우지 않는다.
//
// 잔액을 따로 저장하지 않고 이번 달 기록을 더해서 구한다. 그래서 달이 바뀌면 잔액이 저절로 0이 된다.
// source_key 는 "무엇 때문에 생긴 기록인지"이다. 회원마다 하나뿐이라 같은 일로 두 번 주거나 빼지 않는다.
// 종류는 enum 이 아닌 글자로 저장한다. 그래야 종류를 늘릴 때 운영 DB 의 열을 고치지 않아도 된다.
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

    // 잔액에 더할 값. 받으면 0 이상, 쓰면 음수
    @Column(nullable = false)
    private int amount;

    // 한도가 없었다면 받았을 스푼. amount 보다 크면 한도에 걸려 일부만 받은 것이다. 쓴 기록에서는 가격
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
