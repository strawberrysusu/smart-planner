package com.planner.label;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LabelRepository extends JpaRepository<Label, Long> {

    List<Label> findByUserIdOrderBySortOrderAsc(Long userId);

    List<Label> findByUserIdInOrderBySortOrderAsc(Collection<Long> userIds);

    Optional<Label> findByIdAndUserId(Long id, Long userId);

    boolean existsByUserId(Long userId);

    boolean existsByUserIdAndName(Long userId, String name);

    long countByUserId(Long userId);

}
