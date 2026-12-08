package com.planner.interview;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// interview_questions 표에서 읽고 쓰는 창구
public interface InterviewQuestionRepository extends JpaRepository<InterviewQuestion, Long> {

    // 한 회원의 질문을 넣은 순서대로
    List<InterviewQuestion> findByUserIdOrderByIdAsc(Long userId);

    // 이 번호의 질문이 이 회원의 것일 때만 찾아 준다. 남의 질문이면 비어 있다
    Optional<InterviewQuestion> findByIdAndUserId(Long id, Long userId);

    // 이 회원에게 질문이 하나라도 있는지
    boolean existsByUserId(Long userId);

    // 이 회원의 질문 수
    long countByUserId(Long userId);

}
