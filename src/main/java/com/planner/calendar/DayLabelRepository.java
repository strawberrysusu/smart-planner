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

// day_labels 표에서 읽고 쓰는 창구
public interface DayLabelRepository extends JpaRepository<DayLabel, Long> {

    // 한 회원의 한 날짜 줄
    Optional<DayLabel> findByUserIdAndLabelDate(Long userId, LocalDate labelDate);

    // 한 회원의 기간 안 줄들 (한 달 치를 읽을 때)
    List<DayLabel> findByUserIdAndLabelDateBetween(Long userId, LocalDate start, LocalDate end);

    // 여러 회원의 기간 안 줄들 (팀 캘린더용)
    List<DayLabel> findByUserIdInAndLabelDateBetween(Collection<Long> userIds, LocalDate start, LocalDate end);

    // 라벨마다 이 회원의 날짜 몇 개에 붙어 있는지 (설정 화면에서 "12일에 붙어 있음"을 보여 줄 때)
    @Query("select d.labelId as labelId, count(d) as days from DayLabel d where d.userId = :userId group by d.labelId")
    List<LabelDays> countDaysByLabel(@Param("userId") Long userId);

    // 이 회원의 날짜 중 이 라벨이 붙은 날짜 수 (라벨을 지우기 직전에, 화면이 본 숫자와 같은지 다시 셀 때)
    long countByUserIdAndLabelId(Long userId, Long labelId);

    // 위 질문의 답 한 줄: 라벨 번호와 날짜 수
    interface LabelDays {
        Long getLabelId();

        long getDays();
    }

    // 이 회원의 날짜 중 이 라벨이 붙은 줄을 전부 지운다 (라벨을 지울 때)
    @Modifying
    @Transactional
    @Query("delete from DayLabel d where d.userId = :userId and d.labelId = :labelId")
    int deleteByUserIdAndLabelId(@Param("userId") Long userId, @Param("labelId") Long labelId);

}
