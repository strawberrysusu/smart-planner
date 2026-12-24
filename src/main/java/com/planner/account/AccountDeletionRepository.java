package com.planner.account;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface AccountDeletionRepository extends JpaRepository<AccountDeletion, Long> {

    Optional<AccountDeletion> findByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from AccountDeletion d where d.userId = :userId")
    Optional<AccountDeletion> lockByUserId(@Param("userId") Long userId);

    @Query("select d.userId from AccountDeletion d where d.completedAt is null and d.scheduledFor <= :now"
            + " order by d.scheduledFor asc, d.id asc")
    List<Long> findDueUserIds(@Param("now") LocalDateTime now, Pageable limit);

}
