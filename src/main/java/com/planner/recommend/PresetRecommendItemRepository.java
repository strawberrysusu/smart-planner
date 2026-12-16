package com.planner.recommend;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PresetRecommendItemRepository extends JpaRepository<PresetRecommendItem, Long> {

    List<PresetRecommendItem> findBySituationOrderBySortOrderAsc(String situation);

}
