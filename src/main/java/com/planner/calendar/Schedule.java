package com.planner.calendar;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// 시간이 있는 일정 하나 (schedules 표의 한 줄). 예: 12월 9일 14:00 치과
@Entity
@Table(name = "schedules")
public class Schedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 몇 번 회원의 일정인지
    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private LocalDate scheduleDate;

    // 시작 시각. 반드시 있다
    @Column(nullable = false)
    private LocalTime startTime;

    // 끝나는 시각. 없어도 된다(null)
    private LocalTime endTime;

    @Column(nullable = false, length = 50)
    private String title;

    protected Schedule() {
    }

    public Schedule(Long userId, LocalDate scheduleDate, LocalTime startTime, LocalTime endTime, String title) {
        this.userId = userId;
        this.scheduleDate = scheduleDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.title = title;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public LocalDate getScheduleDate() {
        return scheduleDate;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public String getTitle() {
        return title;
    }

    // 날짜, 시간, 제목을 고친다
    public void update(LocalDate scheduleDate, LocalTime startTime, LocalTime endTime, String title) {
        this.scheduleDate = scheduleDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.title = title;
    }

}
