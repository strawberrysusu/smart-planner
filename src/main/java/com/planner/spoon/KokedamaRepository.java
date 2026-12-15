package com.planner.spoon;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// kokedamas 표에서 읽고 쓰는 창구
public interface KokedamaRepository extends JpaRepository<Kokedama, Long> {

    Optional<Kokedama> findByUserIdAndMonthKey(Long userId, String monthKey);

}
