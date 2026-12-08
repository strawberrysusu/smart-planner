package com.planner.recommend;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// recommend_items 표에서 읽고 쓰는 창구
public interface RecommendItemRepository extends JpaRepository<RecommendItem, Long> {

    // 한 회원의 항목 전부를 넣은 순서대로
    List<RecommendItem> findByUserIdOrderByIdAsc(Long userId);

    // 한 목록의 항목들을 넣은 순서대로
    List<RecommendItem> findByCategoryIdOrderByIdAsc(Long categoryId);

    // 이 번호의 항목이 이 회원의 것일 때만 찾아 준다. 남의 항목이면 비어 있다
    Optional<RecommendItem> findByIdAndUserId(Long id, Long userId);

}
