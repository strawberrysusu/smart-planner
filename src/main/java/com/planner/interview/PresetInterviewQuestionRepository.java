package com.planner.interview;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PresetInterviewQuestionRepository extends JpaRepository<PresetInterviewQuestion, Long> {

    List<PresetInterviewQuestion> findBySituationOrderBySortOrderAsc(String situation);

}
