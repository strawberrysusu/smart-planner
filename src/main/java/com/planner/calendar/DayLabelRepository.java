package com.planner.calendar;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface DayLabelRepository extends JpaRepository<DayLabel, Long> {

    Optional<DayLabel> findByUserIdAndLabelDate(Long userId, LocalDate labelDate);

    List<DayLabel> findByUserIdAndLabelDateBetween(Long userId, LocalDate start, LocalDate end);

    List<DayLabel> findByUserIdInAndLabelDateBetween(Collection<Long> userIds, LocalDate start, LocalDate end);

    @Query("select d.labelId as labelId, count(d) as days from DayLabel d where d.userId = :userId group by d.labelId")
    List<LabelDays> countDaysByLabel(@Param("userId") Long userId);

    long countByUserIdAndLabelId(Long userId, Long labelId);

    interface LabelDays {
        Long getLabelId();

        long getDays();
    }

    @Modifying
    @Transactional
    @Query("delete from DayLabel d where d.userId = :userId and d.labelId = :labelId")
    int deleteByUserIdAndLabelId(@Param("userId") Long userId, @Param("labelId") Long labelId);

}
