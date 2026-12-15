package com.planner.spoon;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

// spoon_entries 표에서 읽고 쓰는 창구
public interface SpoonEntryRepository extends JpaRepository<SpoonEntry, Long> {

    Optional<SpoonEntry> findByUserIdAndSourceKey(Long userId, String sourceKey);

    // 스푼 기록이 있는 지난달들. 최근 달부터
    @Query("select distinct e.monthKey from SpoonEntry e where e.userId = :userId and e.monthKey < :thisMonth"
            + " order by e.monthKey desc")
    List<String> monthsBefore(@Param("userId") Long userId, @Param("thisMonth") String thisMonth);

    // 그 달에 받은 것에서 쓴 것을 뺀 잔액
    @Query("select coalesce(sum(e.amount), 0) from SpoonEntry e where e.userId = :userId and e.monthKey = :monthKey")
    long balance(@Param("userId") Long userId, @Param("monthKey") String monthKey);

    // 그 달에 받은 합계. 쓴 것은 빼지 않는다 (써도 한도가 다시 늘지 않는다)
    @Query("select coalesce(sum(e.amount), 0) from SpoonEntry e"
            + " where e.userId = :userId and e.monthKey = :monthKey and e.kind = 'EARN'")
    long earnedInMonth(@Param("userId") Long userId, @Param("monthKey") String monthKey);

    // 그 주에 받은 합계. 주 중간에 달이 바뀌어도 이어서 센다
    @Query("select coalesce(sum(e.amount), 0) from SpoonEntry e"
            + " where e.userId = :userId and e.weekStart = :weekStart and e.kind = 'EARN'")
    long earnedInWeek(@Param("userId") Long userId, @Param("weekStart") LocalDate weekStart);

}
