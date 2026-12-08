package com.planner.goal;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 한 회원의 목표 하나 (goals 표의 한 줄). 예: "토익 900점", 목표 날짜 2027-03-31.
// 날짜는 없어도 된다. 다 했으면 다 한 시각이 적힌다.
// 한 사람의 목표 중에 같은 이름이 두 개 생기지 않게 DB가 막는다 (MySQL 에서는 대소문자도 같은 것으로 본다)
@Entity
@Table(name = "goals", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "title" }))
public class Goal {

    // 한 사람이 가질 수 있는 목표 수
    public static final int MAX_PER_USER = 20;

    // 목표 이름 최대 글자 수 (사람이 보는 글자로 센다. Letters 참고)
    public static final int TITLE_MAX = 30;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 몇 번 회원의 목표인지
    @Column(nullable = false)
    private Long userId;

    // 목표 이름. 글자 수 검사(30자)는 컨트롤러가 하고, 칸은 넉넉히 둔다
    @Column(nullable = false, length = 60)
    private String title;

    // 목표 날짜. 없어도 된다(null)
    private LocalDate targetDate;

    // 다 한 시각 (한국 시간). 아직 안 했으면 비어 있다(null)
    private LocalDateTime doneAt;

    // 만든 시각 (한국 시간)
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

    // 다 했으면 true
    public boolean isDone() {
        return doneAt != null;
    }

    // 다 했다고 적거나(now) 다시 안 한 것으로 돌린다. 이미 다 한 목표를 또 "다 했다"로 보내면 처음 시각을 그대로 둔다
    public void changeDone(boolean done, LocalDateTime now) {
        if (!done) {
            this.doneAt = null;
        } else if (this.doneAt == null) {
            this.doneAt = now;
        }
    }

}
