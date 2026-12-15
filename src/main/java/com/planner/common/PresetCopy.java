package com.planner.common;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "preset_copies", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "kind" }))
public class PresetCopy {

    public static final String RECOMMEND = "RECOMMEND";
    public static final String RECOMMEND_POPULAR = "RECOMMEND_POPULAR";

    public static final String INTERVIEW = "INTERVIEW";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 20)
    private String kind;

    @Column(nullable = false)
    private LocalDateTime copiedAt;

    protected PresetCopy() {
    }

    public PresetCopy(Long userId, String kind, LocalDateTime copiedAt) {
        this.userId = userId;
        this.kind = kind;
        this.copiedAt = copiedAt;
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

    public LocalDateTime getCopiedAt() {
        return copiedAt;
    }

}
