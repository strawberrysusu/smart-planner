package com.planner.spoon;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 산 달의 것만 보관함에 보여, 안 쓴 물건은 달이 바뀌면 사라진다. entry_id는 유일해 한 번 내고 두 개를 못 받는다.
@Entity
@Table(name = "spoon_items", indexes = @Index(name = "idx_spoon_items_month", columnList = "user_id, month_key"),
        uniqueConstraints = @UniqueConstraint(name = "uk_spoon_items_entry", columnNames = "entry_id"))
public class SpoonItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    // 운영 DB 열 변경 없이 종류를 늘리도록 문자열
    @Column(nullable = false, length = 30)
    private String item;

    @Column(name = "entry_id", nullable = false)
    private Long entryId;

    @Column(name = "month_key", nullable = false, length = 7)
    private String monthKey;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    // 물·영양제는 쓴 때, 액세서리는 단 때. 보관함에 있으면 null
    @Column(name = "used_at")
    private LocalDateTime usedAt;

    // 영양제로 얻은 색. 그 밖에는 null
    @Column(length = 20)
    private String color;

    protected SpoonItem() {
    }

    SpoonItem(SpoonShopItem item, SpoonEntry paid) {
        this.userId = paid.getUserId();
        this.item = item.name();
        this.entryId = paid.getId();
        this.monthKey = paid.getMonthKey();
        this.createdAt = paid.getCreatedAt();
    }

    public Long getId() {
        return id;
    }

    public boolean is(SpoonShopItem kind) {
        return kind.name().equals(item);
    }

    public SpoonShopItem.Slot slot() {
        return SpoonShopItem.valueOf(item).slot();
    }

    public boolean isUsed() {
        return usedAt != null;
    }

    public String getColor() {
        return color;
    }

    void use(LocalDateTime now) {
        this.usedAt = now;
    }

    void useForColor(KokedamaColor color, LocalDateTime now) {
        this.color = color.name();
        use(now);
    }

    void putBack() {
        this.usedAt = null;
    }

}
