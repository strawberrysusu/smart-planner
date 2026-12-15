package com.planner.spoon;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

// spoon_items 표에서 읽고 쓰는 창구
public interface SpoonItemRepository extends JpaRepository<SpoonItem, Long> {

    boolean existsByEntryId(Long entryId);

    // 그 달에 산 물건 전부 (쓴 것도 포함). 먼저 산 것부터
    List<SpoonItem> findByUserIdAndMonthKeyOrderByIdAsc(Long userId, String monthKey);

}
