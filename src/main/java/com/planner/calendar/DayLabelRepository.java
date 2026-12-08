package com.planner.calendar;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// day_labels 표에서 읽고 쓰는 창구
public interface DayLabelRepository extends JpaRepository<DayLabel, Long> {

    // 한 회원의 한 날짜 줄
    Optional<DayLabel> findByUserIdAndLabelDate(Long userId, LocalDate labelDate);

    // 한 회원의 기간 안 줄들 (한 달 치를 읽을 때)
    List<DayLabel> findByUserIdAndLabelDateBetween(Long userId, LocalDate start, LocalDate end);

    // 여러 회원의 기간 안 줄들 (팀 캘린더용)
    List<DayLabel> findByUserIdInAndLabelDateBetween(Collection<Long> userIds, LocalDate start, LocalDate end);

}
