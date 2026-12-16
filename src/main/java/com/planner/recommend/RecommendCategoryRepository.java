package com.planner.recommend;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RecommendCategoryRepository extends JpaRepository<RecommendCategory, Long> {

    List<RecommendCategory> findByUserIdOrderBySortOrderAsc(Long userId);

    Optional<RecommendCategory> findByIdAndUserId(Long id, Long userId);

    boolean existsByUserId(Long userId);

}
