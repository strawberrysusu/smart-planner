package com.planner.label;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// labels 표에서 읽고 쓰는 창구
public interface LabelRepository extends JpaRepository<Label, Long> {

    // 한 회원의 라벨을 순서대로
    List<Label> findByUserIdOrderBySortOrderAsc(Long userId);

    // 여러 회원의 라벨을 한 번에 (팀 캘린더용)
    List<Label> findByUserIdInOrderBySortOrderAsc(Collection<Long> userIds);

    // 이 번호의 라벨이 이 회원의 것일 때만 찾아 준다. 남의 라벨이면 비어 있다
    Optional<Label> findByIdAndUserId(Long id, Long userId);

    // 이 회원에게 라벨이 하나라도 있는지
    boolean existsByUserId(Long userId);

    // 이 회원에게 이 이름의 라벨이 있는지. DB 가 비교하므로 운영 MySQL 에서는 "같은 이름 금지" 약속과 같은 기준이다
    boolean existsByUserIdAndName(Long userId, String name);

    // 이 회원의 라벨 수
    long countByUserId(Long userId);

}
