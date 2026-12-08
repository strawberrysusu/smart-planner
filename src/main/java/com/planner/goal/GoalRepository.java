package com.planner.goal;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// goals 표에서 읽고 쓰는 창구
public interface GoalRepository extends JpaRepository<Goal, Long> {

    // 한 회원의 목표를 만든 순서대로 (보여 줄 순서는 화면이 정한다. goals.ts 의 sortGoals)
    List<Goal> findByUserIdOrderByIdAsc(Long userId);

    // 이 번호의 목표가 이 회원의 것일 때만 찾아 준다. 남의 목표면 비어 있다
    Optional<Goal> findByIdAndUserId(Long id, Long userId);

    // 이 회원의 목표 수
    long countByUserId(Long userId);

}
