package com.planner.task;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// task_lists 표에서 읽고 쓰는 창구. 모든 메서드가 회원 번호를 받아서 그 회원의 목록만 다룬다
public interface TaskListRepository extends JpaRepository<TaskList, Long> {

    // 한 회원의 목록을 만든 순서대로
    List<TaskList> findByUserIdOrderByIdAsc(Long userId);

    // 이 회원의 이 번호 목록. 남의 목록이면 비어 있다
    Optional<TaskList> findByUserIdAndClientKey(Long userId, String clientKey);

    long countByUserId(Long userId);

    void deleteByUserIdAndClientKey(Long userId, String clientKey);

}
