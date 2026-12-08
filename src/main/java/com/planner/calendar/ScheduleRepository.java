package com.planner.calendar;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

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

    // 알릴 시각이 지났는데(now 이전) 아직 처리하지 않은 일정들. 알릴 시각이 이른 것부터
    @Query("select s from Schedule s where s.remindedAt is null and s.remindAt <= :now order by s.remindAt asc, s.id asc")
    List<Schedule> findDueReminders(@Param("now") LocalDateTime now, Pageable pageable);

    // 이 일정에 "처리했다"는 표시를 한다. 바뀐 줄 수(0 또는 1)를 돌려준다.
    // 아직 표시가 없고, 알릴 시각이 읽었을 때와 같을 때만 바뀐다.
    // 그래서 알림 작업이 두 번 겹쳐 돌아도 1을 받는 쪽은 한 번뿐이다 (DB가 이 줄을 한 번에 하나씩만 고친다).
    // 그사이 회원이 일정 시각을 고쳤으면 0이 되고, 새 시각에 다시 처리된다
    @Modifying
    @Transactional
    @Query("update Schedule s set s.remindedAt = :now"
            + " where s.id = :id and s.remindedAt is null and s.remindAt = :remindAt")
    int markReminded(@Param("id") Long id, @Param("remindAt") LocalDateTime remindAt,
            @Param("now") LocalDateTime now);

}
