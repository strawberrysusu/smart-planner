package com.planner.demo;

import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

// 시연에서 추가한 일정만 담는다. user_id는 예시 번호이며 실회원 테이블과 관계가 없다.
@Entity
@Table(name = "demo_schedules", indexes = @Index(name = "idx_demo_schedules_expiry", columnList = "expires_at"))
class DemoSchedule {
    @Embeddable
    record Key(@Column(name = "session_key", length = 36) String sessionKey, int id) implements Serializable {}

    @EmbeddedId
    Key pk;
    @Column(name = "user_id", nullable = false)
    int userId;
    @Column(nullable = false, length = 50)
    String title;
    @Column(name = "schedule_date", nullable = false)
    LocalDate date;
    @Column(name = "start_time", nullable = false)
    LocalTime time;
    @Column(name = "expires_at", nullable = false)
    Instant expiresAt;

    protected DemoSchedule() {}

    DemoSchedule(Key pk, int userId, String title, LocalDate date, LocalTime time, Instant expiresAt) {
        this.pk = pk;
        this.userId = userId;
        this.title = title;
        this.date = date;
        this.time = time;
        this.expiresAt = expiresAt;
    }
}
