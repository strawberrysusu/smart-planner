package com.planner.account;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountDeletionRepository extends JpaRepository<AccountDeletion, Long> {

    Optional<AccountDeletion> findByUserId(Long userId);

    @Query("select d from AccountDeletion d where d.completedAt is null and d.scheduledFor <= :now"
            + " order by d.scheduledFor asc, d.id asc")
    List<AccountDeletion> findDue(@Param("now") LocalDateTime now, Pageable limit);

}
