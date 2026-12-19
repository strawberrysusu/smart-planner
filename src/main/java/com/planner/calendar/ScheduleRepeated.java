package com.planner.calendar;

// 반복 회차를 만들었다. 원본에 딸린 설정(추가 알림, 부재중 표시)은 각 담당이 같은 트랜잭션에서 복사한다.
public record ScheduleRepeated(long sourceId, Schedule copy) {}
