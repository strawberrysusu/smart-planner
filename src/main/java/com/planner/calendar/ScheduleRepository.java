package com.planner.calendar;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.LockModeType;

// schedules 표에서 읽고 쓰는 창구
public interface ScheduleRepository extends JpaRepository<Schedule, Long> {

    @Query("""
            select s from Schedule s where s.userId = :userId and (
                locate(lower(:q), lower(s.title)) > 0 or locate(lower(:q), lower(s.memo)) > 0
                or locate(lower(:q), lower(s.location)) > 0)
            order by s.scheduleDate, s.startTime, s.id
            """)
    List<Schedule> search(@Param("userId") Long userId, @Param("q") String q);

    // 일반 조회는 @SQLRestriction으로 삭제분을 제외한다. 복원과 만료 정리만 직접 조회한다.
    @Query(value = """
            select id from schedules where user_id = :userId and schedule_date = :day and deleted_at >= :since
            order by deleted_at desc, id desc limit 1 for update
            """, nativeQuery = true)
    Optional<Long> latestDeleted(@Param("userId") Long userId, @Param("day") LocalDate day,
            @Param("since") LocalDateTime since);

    @Modifying
    @Query(value = """
            update schedules set deleted_at = null,
                reminded_at = case when reminded_at is null and remind_at < :now then :now else reminded_at end
            where user_id = :userId and id = :id and deleted_at is not null
            """, nativeQuery = true)
    int restore(@Param("userId") Long userId, @Param("id") Long id, @Param("now") LocalDateTime now);

    @Modifying
    @Query(value = "delete from schedules where user_id = :userId and deleted_at < :since", nativeQuery = true)
    void purgeExpired(@Param("userId") Long userId, @Param("since") LocalDateTime since);

    @Query(value = "select count(*) from schedules where user_id = :userId and request_id = :requestId"
            + " and deleted_at is not null", nativeQuery = true)
    long countDeletedRequest(@Param("userId") Long userId, @Param("requestId") String requestId);

    // 한 회원의 기간 안 일정을 날짜, 시작 시각 순서로
    List<Schedule> findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(
            Long userId, LocalDate start, LocalDate end);

    // 여러 회원의 기간 안 일정 (팀 캘린더용)
    List<Schedule> findByUserIdInAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(
            Collection<Long> userIds, LocalDate start, LocalDate end);

    // 이 번호의 일정이 이 회원의 것일 때만 찾아 준다. 남의 일정이면 비어 있다
    Optional<Schedule> findByIdAndUserId(Long id, Long userId);

    // 이 회원이 이 요청 번호로 이미 만든 일정 (같은 "일정 추가"를 다시 보냈을 때)
    Optional<Schedule> findByUserIdAndRequestId(Long userId, String requestId);

    // 이 회원의 그날 일정 수 (하루 50개 제한)
    long countByUserIdAndScheduleDate(Long userId, LocalDate scheduleDate);

    // 이 회원의 모든 일정 수 (모두 합쳐 5000개 제한)
    long countByUserId(Long userId);

    // 위와 같은데, 찾으면서 그 일정 줄을 잠근다 (일정을 고치거나 지울 때).
    // 잠근 동안 알림 작업의 "처리했다" 표시(markReminded)는 이 일이 끝날 때까지 기다렸다가, 바뀐 뒤의 값을 보고 판단한다.
    // 그래서 고치기가 알림 작업이 남긴 표시를 옛 값(비어 있음)으로 덮어써서 같은 알림이 두 번 가는 일이 없다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Schedule s where s.id = :id and s.userId = :userId")
    Optional<Schedule> findByIdAndUserIdForUpdate(@Param("id") Long id, @Param("userId") Long userId);

    // 알릴 시각이 지났는데(now 이전) 아직 처리하지 않은 일정들. 알릴 시각이 이른 것부터
    @Query("select s from Schedule s where s.remindedAt is null and s.remindAt <= :now order by s.remindAt asc, s.id asc")
    List<Schedule> findDueReminders(@Param("now") LocalDateTime now, Pageable pageable);

    // 알릴 시각이 지났고 아직 처리하지 않았는데, 일정이 이미 시작한(시작 시각 <= now) 줄을 한 번에 "처리했다"로 표시한다.
    // 알림은 만들지 않는다 (시작한 일정을 알리는 것은 너무 늦다). 바뀐 줄 수를 돌려준다.
    // 서버가 오래 꺼져 있었거나 지난 알림이 쌓여도 한 문장으로 끝내서, 다른 사람의 알림 처리가 밀리지 않게 한다 (독립 리뷰 E3).
    // 그사이 회원이 일정을 고치는 중이면(일정 줄 잠금) 그 일이 끝날 때까지 기다렸다가 바뀐 뒤의 값으로 다시 판단한다
    @Modifying
    @Transactional
    @Query("update Schedule s set s.remindedAt = :now where s.remindedAt is null and s.remindAt <= :now"
            + " and (s.scheduleDate < :today or (s.scheduleDate = :today and s.startTime <= :time))")
    int markStartedAsReminded(@Param("now") LocalDateTime now, @Param("today") LocalDate today,
            @Param("time") LocalTime time);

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
