package com.planner.activity;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActivityRepository extends JpaRepository<ActivityLog, Long> {

    List<ActivityLog> findByUserIdOrderByIdDesc(Long userId, Pageable pageable);

    List<ActivityLog> findByUserIdAndIdLessThanOrderByIdDesc(Long userId, Long id, Pageable pageable);

    List<ActivityLog> findByUserIdAndCategoryOrderByIdDesc(Long userId, ActivityCategory category, Pageable pageable);

    List<ActivityLog> findByUserIdAndCategoryAndIdLessThanOrderByIdDesc(Long userId, ActivityCategory category, Long id,
            Pageable pageable);

}
