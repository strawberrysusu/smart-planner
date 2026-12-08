package com.planner.label;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

// preset_labels 표에서 읽고 쓰는 창구
public interface PresetLabelRepository extends JpaRepository<PresetLabel, Long> {

    // 한 상황의 기본 라벨을 순서대로
    List<PresetLabel> findBySituationOrderBySortOrderAsc(String situation);

}
