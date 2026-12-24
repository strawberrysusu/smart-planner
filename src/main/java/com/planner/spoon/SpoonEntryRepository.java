package com.planner.spoon;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpoonEntryRepository extends JpaRepository<SpoonEntry, Long> {

    Optional<SpoonEntry> findByUserIdAndSourceKey(Long userId, String sourceKey);

    @Query("select min(e.monthKey) from SpoonEntry e where e.userId = :userId")
    String firstMonth(@Param("userId") Long userId);

    @Query("select coalesce(sum(e.amount), 0) from SpoonEntry e where e.userId = :userId and e.monthKey = :monthKey"
            + " and e.kind in ('EARN', 'SPEND')")
    long legacyBalance(@Param("userId") Long userId, @Param("monthKey") String monthKey);

    @Query("select count(e) > 0 from SpoonEntry e where e.userId = :userId and e.monthKey = :month and e.kind in ('ACTIVITY','EVENT','TEAM','CHECKIN')")
    boolean hasActivity(@Param("userId") Long userId, @Param("month") String month);

    interface Day {
        LocalDate getDay();
        long getActivity();
        long getCompletions();
        int getLowest();
        int getHighest();
        long getEventCount();
        long getTeamCount();
        Integer getTarget();
        Integer getPace();
        Integer getGauge();
        int getOpening();
        int getCheckins();
        int getNextWeek();
    }

    @Query("""
            select cast(e.createdAt as LocalDate) as day,
                sum(case when e.kind = 'ACTIVITY' then e.requestedAmount else 0 end) as activity,
                sum(case when e.kind = 'ACTIVITY' then 1 else 0 end) as completions,
                min(case when e.kind = 'ACTIVITY' then e.requestedAmount else null end) as lowest,
                max(case when e.kind = 'ACTIVITY' then e.requestedAmount else null end) as highest,
                sum(case when e.kind = 'EVENT' then 1 else 0 end) as eventCount,
                sum(case when e.kind = 'TEAM' then 1 else 0 end) as teamCount,
                max(case when e.kind = 'GAUGE' then e.requestedAmount else null end) as gauge,
                max(case when e.kind = 'START' then e.amount else 0 end) as opening,
                max(case when e.kind = 'CHECKIN' then 1 else 0 end) as checkins,
                max(case when e.kind = 'WEEKPACE' then 1 else 0 end) as nextWeek,
                max(case when e.kind in ('PACE','WEEKPACE') then e.requestedAmount else null end) as pace,
                max(case when e.kind = 'TARGET' then e.requestedAmount else null end) as target
            from SpoonEntry e where e.userId = :userId and e.kind in ('START','TARGET','GAUGE','PACE','WEEKPACE','ACTIVITY','EVENT','TEAM','CHECKIN')
            and e.createdAt < :until
            group by cast(e.createdAt as LocalDate) order by cast(e.createdAt as LocalDate)
            """)
    List<Day> history(@Param("userId") Long userId, @Param("until") LocalDateTime until);

    @Query("select sum(e.amount) from SpoonEntry e where e.userId = :userId and e.kind in ('START','PURCHASE')")
    Long wallet(@Param("userId") Long userId);
}
