package com.planner.recommend;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// recommend_categories 표에서 읽고 쓰는 창구
public interface RecommendCategoryRepository extends JpaRepository<RecommendCategory, Long> {

    // 한 회원의 목록을 순서대로
    List<RecommendCategory> findByUserIdOrderBySortOrderAsc(Long userId);

    // 이 번호의 목록이 이 회원의 것일 때만 찾아 준다. 남의 목록이면 비어 있다
    Optional<RecommendCategory> findByIdAndUserId(Long id, Long userId);

    // 이 회원에게 목록이 하나라도 있는지
    boolean existsByUserId(Long userId);

}
