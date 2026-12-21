package com.planner.spoon;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface KokedamaRepository extends JpaRepository<Kokedama, Long> {

    Optional<Kokedama> findByUserIdAndMonthKey(Long userId, String monthKey);

}
