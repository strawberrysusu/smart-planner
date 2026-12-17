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

// 상점에서 산 물건 한 개 (spoon_items 표). 사는 것과 쓰는 것은 따로라서, 쓰기 전까지 보관함에 남는다.
//
// 산 달(month_key)의 물건만 보관함에 보인다. 그래서 달이 바뀌면 쓰지 않은 물건이 저절로 사라진다.
// entry_id 는 이 물건의 값을 치른 스푼 기록이다. 기록 하나에 물건 하나뿐이라 한 번 내고 두 개를 받지 못한다.
@Entity
@Table(name = "spoon_items", indexes = @Index(name = "idx_spoon_items_month", columnList = "user_id, month_key"),
        uniqueConstraints = @UniqueConstraint(name = "uk_spoon_items_entry", columnNames = "entry_id"))
public class SpoonItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    // SpoonShopItem 의 이름. 종류가 늘어도 운영 DB 의 열을 고치지 않도록 글자로 저장한다
    @Column(nullable = false, length = 30)
    private String item;

    @Column(name = "entry_id", nullable = false)
    private Long entryId;

    @Column(name = "month_key", nullable = false, length = 7)
    private String monthKey;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    // 물과 영양제는 쓴 때, 액세서리는 단 때. 아직 보관함에 있으면 null
    @Column(name = "used_at")
    private LocalDateTime usedAt;

    // 영양제로 얻은 색(KokedamaColor 의 이름). 다른 물건이나 쓰지 않은 영양제는 null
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

    // 뗀 액세서리를 보관함으로 되돌린다
    void putBack() {
        this.usedAt = null;
    }

}
