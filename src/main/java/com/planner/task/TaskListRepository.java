package com.planner.task;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskListRepository extends JpaRepository<TaskList, Long> {

    List<TaskList> findByUserIdOrderByIdAsc(Long userId);

    Optional<TaskList> findByUserIdAndClientKey(Long userId, String clientKey);

    long countByUserId(Long userId);

    void deleteByUserIdAndClientKey(Long userId, String clientKey);

}
