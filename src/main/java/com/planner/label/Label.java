package com.planner.label;

import java.util.List;

import com.planner.spoon.SpoonPolicy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "labels", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "name" }),
        indexes = @Index(name = "idx_labels_user_order", columnList = "user_id, sort_order"))
public class Label {

    public static final List<String> COLORS = List.of("blue", "purple", "green", "orange", "teal", "yellow", "gray");

    public static final int MAX_PER_USER = 20;

    public static final int NAME_MAX = 10;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 20)
    private String name;

    @Column(nullable = false, length = 20)
    private String color;

    @Column(nullable = false)
    private int sortOrder;

    // 사용자가 고친 보상 스푼. 비어 있으면(null) 이름에 맞는 기본값을 쓴다 (spoon/SpoonPolicy)
    private Integer spoonReward;

    protected Label() {
    }

    public Label(Long userId, String name, String color, int sortOrder) {
        this.userId = userId;
        this.name = name;
        this.color = color;
        this.sortOrder = sortOrder;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public String getColor() {
        return color;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    // 이 라벨의 일정을 완료하면 받을 스푼
    public int getSpoonReward() {
        return SpoonPolicy.ruleOf(name).rewardOf(spoonReward);
    }

    // 보상 스푼을 바꾼다. 범위 검사는 LabelService 가 먼저 한다
    public void changeSpoonReward(int spoonReward) {
        this.spoonReward = spoonReward;
    }

    public void change(String name, String color) {
        this.name = name;
        this.color = color;
    }

    public void changeSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

}
