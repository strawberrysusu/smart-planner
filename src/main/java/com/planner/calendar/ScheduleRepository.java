package com.planner.calendar;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// schedules 표에서 읽고 쓰는 창구
public interface ScheduleRepository extends JpaRepository<Schedule, Long> {

    // 한 회원의 기간 안 일정을 날짜, 시작 시각 순서로
    List<Schedule> findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(
            Long userId, LocalDate start, LocalDate end);

    // 여러 회원의 기간 안 일정 (팀 캘린더용)
    List<Schedule> findByUserIdInAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(
            Collection<Long> userIds, LocalDate start, LocalDate end);

    // 이 번호의 일정이 이 회원의 것일 때만 찾아 준다. 남의 일정이면 비어 있다
    Optional<Schedule> findByIdAndUserId(Long id, Long userId);

}
