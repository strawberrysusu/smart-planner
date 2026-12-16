package com.planner.label;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PresetLabelRepository extends JpaRepository<PresetLabel, Long> {

    List<PresetLabel> findBySituationOrderBySortOrderAsc(String situation);

}
