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

public interface ScheduleRepository extends JpaRepository<Schedule, Long> {
    boolean existsByUserId(Long userId);

    // 휴지통에 있는 미완료 일정도 포함하므로 Schedule의 SQLRestriction을 적용하지 않는다.
    @Query(value = """
            select count(*) from schedules
             where user_id = :userId and completed_at is null
               and coalesce(end_date, schedule_date) >= :monday
               and coalesce(end_date, schedule_date) < :nextMonday
               and (deleted_at is not null or coalesce(end_date, schedule_date) < :today
                    or (coalesce(end_date, schedule_date) = :today and end_time <= :time
                        and (all_day = false or start_time <> '00:00:00' or end_time <> '23:59:00')))
            """, nativeQuery = true)
    long countWeeklySetbacks(@Param("userId") Long userId, @Param("monday") LocalDate monday,
            @Param("nextMonday") LocalDate nextMonday, @Param("today") LocalDate today, @Param("time") LocalTime time);

    @Query(value = "select schedule_id from repeat_slots where schedule_id in (:ids)", nativeQuery = true)
    List<Long> findRecurringScheduleIds(@Param("ids") List<Long> ids);

    default java.util.Set<Long> recurringIdsFor(List<Schedule> rows) {
        var ids = new java.util.LinkedHashSet<Long>();
        for (int i = 0; i < rows.size(); i += 500) {
            ids.addAll(findRecurringScheduleIds(rows.subList(i, Math.min(i + 500, rows.size())).stream()
                    .map(Schedule::getId).toList()));
        }
        return ids;
    }


    @Query("""
            select s.occurrenceLabelId as labelId, count(s) as uses from Schedule s
            where s.userId = :userId and s.occurrenceLabelId > 0
              and not exists (select r.id from RepeatSlot r where r.schedule = s)
            group by s.occurrenceLabelId
            """)
    List<LabelUsage> countSchedulesByLabel(@Param("userId") Long userId);

    interface LabelUsage {
        Long getLabelId();
        long getUses();
    }

    List<Schedule> findByUserIdAndScheduleDateAndStartTime(Long userId, LocalDate date, LocalTime startTime);

    List<Schedule> findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(
            Long userId, LocalDate start, LocalDate end);

    List<Schedule> findByUserIdInAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(
            Collection<Long> userIds, LocalDate start, LocalDate end);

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
            limit :limit offset :offset
            """, nativeQuery = true)
    List<Schedule> findOverlappingDatesSlice(@Param("userIds") Collection<Long> userIds,
            @Param("first") LocalDate first, @Param("last") LocalDate last, @Param("previous") LocalDate previous,
            @Param("earliest") LocalDate earliest, @Param("limit") int limit, @Param("offset") long offset);

    default List<Schedule> findForMonth(Collection<Long> userIds, LocalDate first, LocalDate last) {
        return userIds.isEmpty() ? List.of() : findOverlappingDates(userIds, first, last, first.minusDays(1),
                first.minusDays(Schedule.MAX_RANGE_DAYS - 1L));
    }

    default List<Schedule> findForMonthSlice(Collection<Long> userIds, LocalDate first, LocalDate last, int limit,
            long offset) {
        return userIds.isEmpty() ? List.of() : findOverlappingDatesSlice(userIds, first, last, first.minusDays(1),
                first.minusDays(Schedule.MAX_RANGE_DAYS - 1L), limit, offset);
    }

    @Query("""
            select distinct d from Schedule s join DayLabel d on d.userId = s.userId and d.labelDate = s.scheduleDate
             where s.id in :ids and (s.userId = :viewer or s.privateToMe is null or s.privateToMe = false)
            """)
    List<DayLabel> findOriginLabels(@Param("ids") Collection<Long> ids, @Param("viewer") Long viewer);

    default List<DayLabel> originLabelsForMonth(List<Schedule> schedules, Long viewer, LocalDate first) {
        record Origin(Long owner, LocalDate date) {}
        var origins = new HashSet<Origin>();
        List<Long> ids = new ArrayList<>();
        for (Schedule s : schedules) {
            if (s.getScheduleDate().isBefore(first)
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

    Optional<Schedule> findByIdAndUserId(Long id, Long userId);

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

    long countByUserIdAndScheduleDate(Long userId, LocalDate scheduleDate);

    long countByUserId(Long userId);

    // 라벨을 직접 고르지 않은 일정은 그 날짜의 라벨을 따른다. 휴지통에 있는 일정도 복원한 뒤 맞게 보이도록 함께 바꾼다.
    @Modifying
    @Query(value = """
            update schedules set spoon_label_id = :labelId, spoon_reward = :reward
             where user_id = :userId and schedule_date = :date and completed_at is null and occurrence_label_id is null
            """, nativeQuery = true)
    int changeDayReward(@Param("userId") Long userId, @Param("date") LocalDate date, @Param("labelId") Long labelId,
            @Param("reward") int reward);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Schedule s where s.id = :id and s.userId = :userId")
    Optional<Schedule> findByIdAndUserIdForUpdate(@Param("id") Long id, @Param("userId") Long userId);

    @Query("""
            select s from Schedule s
            where s.deletedAt is null and s.remindedAt is null and s.remindAt <= :now
              and exists (select u.id from User u where u.id = s.userId and u.deletionRequestedAt is null)
            order by s.remindAt asc, s.id asc
            """)
    List<Schedule> findDueReminders(@Param("now") LocalDateTime now, Pageable pageable);

    @Modifying
    @Transactional
    @Query("update Schedule s set s.remindedAt = :now where s.deletedAt is null and s.remindedAt is null and s.remindAt <= :now"
            + " and (s.scheduleDate < :today or (s.scheduleDate = :today and s.startTime <= :time and s.remindMinutes <> com.planner.calendar.Schedule.MIDNIGHT))")
    int markStartedAsReminded(@Param("now") LocalDateTime now, @Param("today") LocalDate today,
            @Param("time") LocalTime time);

    @Modifying
    @Transactional
    @Query("update Schedule s set s.remindedAt = :now"
            + " where s.id = :id and s.deletedAt is null and s.remindedAt is null and s.remindAt = :remindAt")
    int markReminded(@Param("id") Long id, @Param("remindAt") LocalDateTime remindAt,
            @Param("now") LocalDateTime now);

}
