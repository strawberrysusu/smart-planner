package com.planner.calendar;

// 일정의 날짜나 시각이 바뀌었다. 같은 트랜잭션 안에서 처리한다.
public record ScheduleTimeChanged(Long scheduleId) {}
