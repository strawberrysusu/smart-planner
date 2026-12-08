package com.planner.recommend;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

// preset_recommend_items 표에서 읽고 쓰는 창구
public interface PresetRecommendItemRepository extends JpaRepository<PresetRecommendItem, Long> {

    // 한 상황의 기본 추천 항목을 순서대로
    List<PresetRecommendItem> findBySituationOrderBySortOrderAsc(String situation);

}
