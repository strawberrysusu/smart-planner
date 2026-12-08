package com.planner.interview;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

// preset_interview_questions 표에서 읽고 쓰는 창구
public interface PresetInterviewQuestionRepository extends JpaRepository<PresetInterviewQuestion, Long> {

    // 한 상황의 기본 질문을 순서대로
    List<PresetInterviewQuestion> findBySituationOrderBySortOrderAsc(String situation);

}
