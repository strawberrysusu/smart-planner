package com.planner.spoon;

import org.springframework.data.jpa.repository.JpaRepository;

// spoon_items 표에서 읽고 쓰는 창구
public interface SpoonItemRepository extends JpaRepository<SpoonItem, Long> {

    boolean existsByEntryId(Long entryId);

    // 그 달에 사서 아직 쓰지 않은 개수
    long countByUserIdAndMonthKeyAndItemAndUsedAtIsNull(Long userId, String monthKey, String item);

}
