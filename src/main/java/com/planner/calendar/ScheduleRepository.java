package com.planner.calendar;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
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

    // 한 회원의 기간 안 일정을 날짜, 시작 시각 순서로
    List<Schedule> findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(
            Long userId, LocalDate start, LocalDate end);

    // 여러 회원의 기간 안 일정 (팀 캘린더용)
    List<Schedule> findByUserIdInAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(
            Collection<Long> userIds, LocalDate start, LocalDate end);

    // 서로 겹치지 않는 세 집합: 이달에 시작 / 이전에 시작한 명시 범위 / 전날의 기존 야간 일정.
    // UNION ALL 이라 원본을 한 번만 돌려주며, 각 분기에서 회원별 시작일·종료일 색인을 쓸 수 있다.
    // 명시 범위의 1일 00:00 끝점은 이달에 포함하지 않는다. 23:59 끝점은 포함한다.
    @Query(value = """
            select s.* from schedules s
             where s.deleted_at is null and s.user_id in (:userIds) and s.schedule_date between :first and :last
            union all
            select s.* from schedules s
             where s.deleted_at is null and s.user_id in (:userIds) and s.schedule_date >= :earliest and s.schedule_date < :first
               and s.end_date >= :first
               and (s.end_date > :first or s.end_time is null or s.end_time <> time '00:00:00')
            union all
            select s.* from schedules s
             where s.deleted_at is null and s.user_id in (:userIds) and s.schedule_date = :previous and s.end_date is null
               and s.end_time < s.start_time and s.end_time <> time '00:00:00'
            order by schedule_date, start_time, id
            """, nativeQuery = true)
    List<Schedule> findOverlappingDates(@Param("userIds") Collection<Long> userIds,
            @Param("first") LocalDate first, @Param("last") LocalDate last, @Param("previous") LocalDate previous,
            @Param("earliest") LocalDate earliest);

    default List<Schedule> findForMonth(Collection<Long> userIds, LocalDate first, LocalDate last) {
        return userIds.isEmpty() ? List.of() : findOverlappingDates(userIds, first, last, first.minusDays(1),
                first.minusDays(Schedule.MAX_RANGE_DAYS - 1L));
    }

    // 월 경계를 넘은 공개 일정(또는 내 비공개 일정)의 시작일 라벨만 가져온다.
    // 팀원별/일정별로 하나씩 읽지 않고 원본 ID로 묶어서, 정확히 그 회원의 그 날짜만 읽는다.
    @Query("""
            select distinct d from Schedule s join DayLabel d on d.userId = s.userId and d.labelDate = s.scheduleDate
             where s.id in :ids and (s.userId = :viewer or s.privateToMe is null or s.privateToMe = false)
            """)
    List<DayLabel> findOriginLabels(@Param("ids") Collection<Long> ids, @Param("viewer") Long viewer);

    default List<DayLabel> originLabelsForMonth(List<Schedule> schedules, Long viewer, LocalDate first) {
        // 같은 회원의 같은 시작 날짜는 한 번만 조회한다.
        record Origin(Long owner, LocalDate date) {}
        var origins = new HashSet<Origin>();
        List<Long> ids = new ArrayList<>();
        for (Schedule s : schedules) {
            if (s.getEndDate() != null && s.getScheduleDate().isBefore(first)
                    && (!s.isPrivateToMe() || s.getUserId().equals(viewer))
                    && origins.add(new Origin(s.getUserId(), s.getScheduleDate()))) {
                ids.add(s.getId());
            }
        }
        List<DayLabel> labels = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += 500) {
            labels.addAll(findOriginLabels(ids.subList(i, Math.min(i + 500, ids.size())), viewer));
        }
        return labels;
    }

    // 이 번호의 일정이 이 회원의 것일 때만 찾아 준다. 남의 일정이면 비어 있다
    Optional<Schedule> findByIdAndUserId(Long id, Long userId);

    // 이 회원이 이 요청 번호로 이미 만든 일정 (같은 "일정 추가"를 다시 보냈을 때)
    Optional<Schedule> findActiveByUserIdAndRequestId(Long userId, String requestId);

    @Query(value = "select count(*) from schedules where user_id = :uid and request_id = :key and deleted_at is not null", nativeQuery = true)
    long countTrashedRequest(@Param("uid") Long userId, @Param("key") String requestId);

    default Optional<Schedule> findByUserIdAndRequestId(Long userId, String requestId) {
        var active = findActiveByUserIdAndRequestId(userId, requestId);
        if (active.isEmpty() && countTrashedRequest(userId, requestId) != 0) {
            throw new CalendarRuleException(org.springframework.http.HttpStatus.CONFLICT, "이 요청으로 만든 일정은 휴지통에 있어요.");
        }
        return active;
    }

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
    @Query("select s from Schedule s where s.deletedAt is null and s.remindedAt is null and s.remindAt <= :now order by s.remindAt asc, s.id asc")
    List<Schedule> findDueReminders(@Param("now") LocalDateTime now, Pageable pageable);

    // 알릴 시각이 지났고 아직 처리하지 않았는데, 일정이 이미 시작한(시작 시각 <= now) 줄을 한 번에 "처리했다"로 표시한다.
    // 알림은 만들지 않는다 (시작한 일정을 알리는 것은 너무 늦다). 바뀐 줄 수를 돌려준다.
    // 서버가 오래 꺼져 있었거나 지난 알림이 쌓여도 한 문장으로 끝내서, 다른 사람의 알림 처리가 밀리지 않게 한다 (독립 리뷰 E3).
    // 그사이 회원이 일정을 고치는 중이면(일정 줄 잠금) 그 일이 끝날 때까지 기다렸다가 바뀐 뒤의 값으로 다시 판단한다
    @Modifying
    @Transactional
    @Query("update Schedule s set s.remindedAt = :now where s.deletedAt is null and s.remindedAt is null and s.remindAt <= :now"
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
            + " where s.id = :id and s.deletedAt is null and s.remindedAt is null and s.remindAt = :remindAt")
    int markReminded(@Param("id") Long id, @Param("remindAt") LocalDateTime remindAt,
            @Param("now") LocalDateTime now);

}
