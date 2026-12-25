package com.planner.task;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface TaskRepository extends JpaRepository<Task, Long> {

    List<Task> findByUserIdOrderByIdAsc(Long userId);

    List<Task> findByUserIdOrderByIdAsc(Long userId, Pageable pageable);

    Optional<Task> findByUserIdAndClientKey(Long userId, String clientKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Task t where t.userId = :userId and t.clientKey = :key")
    Optional<Task> findForUpdate(@Param("userId") Long userId, @Param("key") String key);

    long countByUserId(Long userId);

    long countByUserIdAndListKey(Long userId, String listKey);

    void deleteByUserIdAndListKey(Long userId, String listKey);

    @Query("select t from Task t join User u on u.id = t.userId where coalesce(u.timezone, 'Asia/Seoul') = :zone"
            + " and u.deletionRequestedAt is null"
            + " and t.completed = false and t.dueDate is not null and t.archivedAt is null"
            + " and t.dueDate between :from and :to"
            + " and (t.remindedTone is null or t.remindedTone <> "
            + "case when t.dueDate < :today then 'overdue' when t.dueDate = :today then 'today' else 'soon' end)"
            + " order by t.dueDate asc, t.id asc")
    List<Task> findDueTaskReminders(@Param("zone") String zone, @Param("today") LocalDate today, @Param("from") LocalDate from,
            @Param("to") LocalDate to, Pageable pageable);

    @Modifying
    @Transactional
    @Query("update Task t set t.remindedTone = :tone where t.id = :id and t.completed = false"
            + " and t.archivedAt is null and t.dueDate is not null"
            + " and (t.remindedTone is null or t.remindedTone <> :tone)")
    int markReminded(@Param("id") Long id, @Param("tone") String tone);

}
