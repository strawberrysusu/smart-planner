package com.planner.notification;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    @Query("select n.id from Notification n where n.mailNextAt <= :now order by n.mailNextAt, n.id")
    List<Long> dueMail(@Param("now") LocalDateTime now, Pageable page);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from Notification n where n.id = :id")
    java.util.Optional<Notification> lockMail(@Param("id") Long id);

    boolean existsByScheduleIdAndOccurrenceDateAndOccurrenceTimeAndLeadMinutes(Long scheduleId,
            java.time.LocalDate date, java.time.LocalTime time, int leadMinutes);

    List<Notification> findTop30ByUserIdOrderByIdDesc(Long userId);

    @Query("""
        select u.id from User u where u.deletionRequestedAt is null
        and coalesce(u.summaryEnabled, true) = true
        and coalesce(u.summaryPreviousDay, true) = :previousDay
        and coalesce(u.summaryMinute, 1260) <= :minute
        and exists (select s.id from Schedule s where s.userId = u.id and s.scheduleDate = :day)
        and not exists (select n.id from Notification n where n.userId = u.id and n.summaryDate = :day)
        order by u.id
        """)
    List<Long> dueSummaries(java.time.LocalDate day, boolean previousDay, int minute, Pageable page);

    boolean existsByUserIdAndSummaryDate(Long userId, java.time.LocalDate day);

    String NOT_TRASHED = " not exists (select 1 from schedules s where s.id = n.schedule_id and s.deleted_at is not null) ";

    String IN_BELL = NOT_TRASHED + " and (n.occurrence_date is null or n.occurrence_date >= :today) "
            + "and (n.summary_date is null or exists (select 1 from schedules ds where ds.user_id = n.user_id "
            + "and ds.schedule_date = n.summary_date and ds.deleted_at is null)) ";

    @Query(value = "select n.* from notifications n where n.user_id = :userId and" + IN_BELL
            + "order by case when n.read_at is null then 0 else 1 end, n.id desc", nativeQuery = true)
    List<Notification> findForBell(@Param("userId") Long userId, @Param("today") java.time.LocalDate today, Pageable pageable);

    @Query(value = "select count(*) from notifications n where n.user_id = :userId and n.read_at is null and" + IN_BELL, nativeQuery = true)
    long unreadForBell(@Param("userId") Long userId, @Param("today") java.time.LocalDate today);

    @Query(value = "select count(*) from notifications n where n.user_id = :userId and n.read_at is null and" + NOT_TRASHED, nativeQuery = true)
    long countByUserIdAndReadAtIsNull(@Param("userId") Long userId);

    @Query(value = "select n.* from notifications n where n.user_id = :userId and n.id < :before and" + NOT_TRASHED
            + "order by n.id desc", nativeQuery = true)
    List<Notification> findHistory(@Param("userId") Long userId, @Param("before") Long before, Pageable pageable);

    @Modifying
    @Transactional
    @Query("update Notification n set n.readAt = :now"
            + " where n.userId = :userId and n.readAt is null and n.id in :ids")
    int markRead(@Param("userId") Long userId, @Param("ids") Collection<Long> ids, @Param("now") LocalDateTime now);

    // 한 팀원이 받았거나 보낸 초대의 (받은 회원, 일정)
    @Query("select i.guest.userId, i.schedule.id from MeetingInvite i where i.guest.id = :memberId or i.host.id = :memberId")
    List<Object[]> inviteNoticesOf(@Param("memberId") Long memberId);

    @Modifying
    @Transactional
    @Query("delete from Notification n where n.userId = :userId and n.scheduleId = :scheduleId")
    int deleteByUserIdAndScheduleId(@Param("userId") Long userId, @Param("scheduleId") Long scheduleId);

    @Modifying
    @Transactional
    @Query("delete from Notification n where n.taskId = :taskId")
    int deleteByTaskId(@Param("taskId") Long taskId);

    @Modifying
    @Transactional
    @Query("delete from Notification n where n.userId = :userId and n.taskId in"
            + " (select t.id from Task t where t.userId = :userId and t.listKey = :listKey)")
    int deleteByUserAndTaskList(@Param("userId") Long userId, @Param("listKey") String listKey);

}
