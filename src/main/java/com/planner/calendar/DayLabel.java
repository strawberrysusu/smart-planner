package com.planner.calendar;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// "누가, 어느 날짜에, 어떤 라벨" 을 적은 한 줄 (day_labels 표).
// 한 사람의 한 날짜에는 라벨이 하나만 들어간다. 같은 (회원, 날짜) 줄이 두 개 생기지 않게 DB가 막는다
@Entity
@Table(name = "day_labels", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "label_date" }))
public class DayLabel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private LocalDate labelDate;

    // labels 표의 몇 번 라벨인지
    @Column(nullable = false)
    private Long labelId;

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

    // 이 날짜의 라벨을 다른 라벨로 바꾼다
    public void changeLabel(Long labelId) {
        this.labelId = labelId;
    }

}
