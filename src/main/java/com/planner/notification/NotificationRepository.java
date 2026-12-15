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

    boolean existsByScheduleIdAndOccurrenceDateAndOccurrenceTimeAndLeadMinutes(Long scheduleId,
            java.time.LocalDate date, java.time.LocalTime time, int leadMinutes);

    List<Notification> findTop30ByUserIdOrderByIdDesc(Long userId);

    String NOT_TRASHED = " not exists (select 1 from schedules s where s.id = n.schedule_id and s.deleted_at is not null) ";

    @Query(value = "select n.* from notifications n where n.user_id = :userId and" + NOT_TRASHED
            + "order by case when n.read_at is null then 0 else 1 end, n.id desc", nativeQuery = true)
    List<Notification> findForBell(@Param("userId") Long userId, Pageable pageable);

    @Query(value = "select count(*) from notifications n where n.user_id = :userId and n.read_at is null and" + NOT_TRASHED, nativeQuery = true)
    long countByUserIdAndReadAtIsNull(@Param("userId") Long userId);

    @Modifying
    @Transactional
    @Query("update Notification n set n.readAt = :now"
            + " where n.userId = :userId and n.readAt is null and n.id in :ids")
    int markRead(@Param("userId") Long userId, @Param("ids") Collection<Long> ids, @Param("now") LocalDateTime now);

}
