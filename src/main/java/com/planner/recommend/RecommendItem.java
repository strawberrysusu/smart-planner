package com.planner.recommend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "recommend_items",
        uniqueConstraints = @UniqueConstraint(columnNames = { "category_id", "title" }),
        indexes = @Index(name = "idx_recommend_items_user", columnList = "user_id"))
public class RecommendItem {

    public static final int MAX_PER_CATEGORY = 30;

    public static final int TITLE_MAX = 30;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long categoryId;

    @Column(nullable = false, length = 60)
    private String title;

    @Column(nullable = false)
    private boolean disabled;

    protected RecommendItem() {
    }

    public RecommendItem(Long userId, Long categoryId, String title) {
        this(userId, categoryId, title, false);
    }

    public RecommendItem(Long userId, Long categoryId, String title, boolean disabled) {
        this.userId = userId;
        this.categoryId = categoryId;
        this.title = title;
        this.disabled = disabled;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public String getTitle() {
        return title;
    }

    public boolean isDisabled() {
        return disabled;
    }

    public void setDisabled(boolean disabled) {
        this.disabled = disabled;
    }

}
