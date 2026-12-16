package com.planner.common;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PresetCopyRepository extends JpaRepository<PresetCopy, Long> {

    boolean existsByUserIdAndKind(Long userId, String kind);

    long countByUserIdAndKind(Long userId, String kind);

}
