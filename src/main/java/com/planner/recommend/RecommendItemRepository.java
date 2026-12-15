package com.planner.recommend;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RecommendItemRepository extends JpaRepository<RecommendItem, Long> {

    List<RecommendItem> findByUserIdOrderByIdAsc(Long userId);

    List<RecommendItem> findByCategoryIdOrderByIdAsc(Long categoryId);

    Optional<RecommendItem> findByIdAndUserId(Long id, Long userId);

}
