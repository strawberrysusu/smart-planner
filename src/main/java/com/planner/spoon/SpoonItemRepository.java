package com.planner.spoon;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SpoonItemRepository extends JpaRepository<SpoonItem, Long> {

    List<SpoonItem> findByUserIdAndMonthKeyOrderByIdAsc(Long userId, String monthKey);

}
