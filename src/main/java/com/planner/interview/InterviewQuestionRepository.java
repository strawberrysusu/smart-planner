package com.planner.interview;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface InterviewQuestionRepository extends JpaRepository<InterviewQuestion, Long> {

    List<InterviewQuestion> findByUserIdOrderByIdAsc(Long userId);

    Optional<InterviewQuestion> findByIdAndUserId(Long id, Long userId);

    boolean existsByUserId(Long userId);

    long countByUserId(Long userId);

}
