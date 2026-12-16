package com.planner.calendar;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "day_labels", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "label_date" }))
public class DayLabel {

    public static final long CUSTOM_ID = -1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private LocalDate labelDate;

    @Column(nullable = false)
    private Long labelId;

    @Column(length = 20)
    private String customName;

    @Column(length = 20)
    private String customColor;

    @Column(length = 36)
    private String customRevision;

    protected DayLabel() {
    }

    public DayLabel(Long userId, LocalDate labelDate, Long labelId) {
        this.userId = userId;
        this.labelDate = labelDate;
        this.labelId = labelId;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public LocalDate getLabelDate() {
        return labelDate;
    }

    public Long getLabelId() {
        return labelId;
    }

    public String getCustomName() {
        return customName;
    }

    public String getCustomColor() {
        return customColor;
    }

    public String getCustomRevision() {
        return customRevision;
    }

    void changeLabel(Long labelId) {
        this.labelId = labelId;
        customName = null;
        customColor = null;
        customRevision = null;
    }

    void changeCustomLabel(String name, String color) {
        labelId = CUSTOM_ID;
        customName = name;
        customColor = color;
        customRevision = UUID.randomUUID().toString();
    }

}
