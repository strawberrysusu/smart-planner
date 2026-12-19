package com.planner.spoon;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpoonEntryRepository extends JpaRepository<SpoonEntry, Long> {

    Optional<SpoonEntry> findByUserIdAndSourceKey(Long userId, String sourceKey);

    @Query("select min(e.monthKey) from SpoonEntry e where e.userId = :userId")
    String firstMonth(@Param("userId") Long userId);

    @Query("select coalesce(sum(e.amount), 0) from SpoonEntry e where e.userId = :userId and e.monthKey = :monthKey")
    long balance(@Param("userId") Long userId, @Param("monthKey") String monthKey);

    // 써도 한도가 다시 늘지 않도록 쓴 것은 빼지 않는다.
    @Query("select coalesce(sum(e.amount), 0) from SpoonEntry e"
            + " where e.userId = :userId and e.monthKey = :monthKey and e.kind = 'EARN'")
    long earnedInMonth(@Param("userId") Long userId, @Param("monthKey") String monthKey);

    // 주 중간에 달이 바뀌어도 이어서 센다.
    @Query("select coalesce(sum(e.amount), 0) from SpoonEntry e"
            + " where e.userId = :userId and e.weekStart = :weekStart and e.kind = 'EARN'")
    long earnedInWeek(@Param("userId") Long userId, @Param("weekStart") LocalDate weekStart);

}
