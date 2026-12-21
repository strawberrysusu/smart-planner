package com.planner.task;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "task_lists", indexes = @Index(name = "idx_task_lists_user", columnList = "user_id, id"),
        uniqueConstraints = @UniqueConstraint(name = "uk_task_lists_user_key", columnNames = { "user_id", "client_key" }))
public class TaskList {

    public static final int KEY_MAX = 64;
    public static final int TITLE_MAX = 50;
    public static final int MAX_PER_USER = 50;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "client_key", nullable = false, length = KEY_MAX)
    private String clientKey;

    @Column(nullable = false, length = TITLE_MAX)
    private String title;

    @Column(nullable = false, length = 20)
    private String color;

    private Boolean shared;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected TaskList() {
    }

    public TaskList(Long userId, String clientKey, String title, String color) {
        this.userId = userId;
        this.clientKey = clientKey;
        this.title = title;
        this.color = color;
        this.shared = false;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getClientKey() {
        return clientKey;
    }

    public String getTitle() {
        return title;
    }

    public String getColor() {
        return color;
    }

    public boolean isShared() {
        return Boolean.TRUE.equals(shared);
    }

    public void changeShared(boolean shared) {
        this.shared = shared;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

}
