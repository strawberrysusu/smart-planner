package com.planner.goal;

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

@Entity
@Table(name = "goals", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "title" }),
        indexes = @Index(name = "idx_goals_user_id", columnList = "user_id, id"))
public class Goal {

    public static final int MAX_PER_USER = 20;

    public static final int TITLE_MAX = 30;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 60)
    private String title;

    private LocalDate targetDate;

    private LocalDateTime doneAt;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected Goal() {
    }

    public Goal(Long userId, String title, LocalDate targetDate, LocalDateTime createdAt) {
        this.userId = userId;
        this.title = title;
        this.targetDate = targetDate;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getTitle() {
        return title;
    }

    public LocalDate getTargetDate() {
        return targetDate;
    }

    public LocalDateTime getDoneAt() {
        return doneAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public boolean isDone() {
        return doneAt != null;
    }

    public void changeDone(boolean done, LocalDateTime now) {
        if (!done) {
            this.doneAt = null;
        } else if (this.doneAt == null) {
            this.doneAt = now;
        }
    }

}
