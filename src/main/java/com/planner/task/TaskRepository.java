package com.planner.task;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

// tasks 표에서 읽고 쓰는 창구. 모든 메서드가 회원 번호를 받아서 그 회원의 할 일만 다룬다
public interface TaskRepository extends JpaRepository<Task, Long> {

    // 한 회원의 할 일을 만든 순서대로
    List<Task> findByUserIdOrderByIdAsc(Long userId);

    // 이 회원의 이 번호 할 일. 남의 할 일이면 비어 있다
    Optional<Task> findByUserIdAndClientKey(Long userId, String clientKey);

    long countByUserId(Long userId);

    // 목록을 지울 때 그 목록에 있던 할 일도 함께 지운다
    void deleteByUserIdAndListKey(Long userId, String listKey);

    // 아직 알리지 않은 단계의 마감 후보들. 오늘 기준 -7일(지남)부터 +3일(곧 마감)까지.
    // reminded_tone 과 지금 단계가 다를 때만 골라서, 같은 단계에서는 다시 알리지 않는다.
    // 보관함에 넣은 할 일은 알리지 않는다 (다 한 일, 마감이 지나 보관한 일).
    // 알릴 날짜가 가까운 것부터 읽는다
    @Query("select t from Task t where t.completed = false and t.dueDate is not null and t.archivedAt is null"
            + " and t.dueDate between :from and :to"
            + " and (t.remindedTone is null or t.remindedTone <> "
            + "case when t.dueDate < :today then 'overdue' when t.dueDate = :today then 'today' else 'soon' end)"
            + " order by t.dueDate asc, t.id asc")
    List<Task> findDueTaskReminders(@Param("today") LocalDate today, @Param("from") LocalDate from,
            @Param("to") LocalDate to, Pageable pageable);

    // 이 할 일에 "이 단계는 알렸다"고 표시한다. 아직 다른 단계이거나 표시가 없을 때만 바뀐다.
    // 바뀐 줄 수(0 또는 1)를 돌려준다. 알림 작업이 두 번 겹쳐 돌아도 1을 받는 쪽은 한 번뿐이다
    @Modifying
    @Transactional
    @Query("update Task t set t.remindedTone = :tone where t.id = :id and t.completed = false"
            + " and t.archivedAt is null and t.dueDate is not null"
            + " and (t.remindedTone is null or t.remindedTone <> :tone)")
    int markReminded(@Param("id") Long id, @Param("tone") String tone);

}
