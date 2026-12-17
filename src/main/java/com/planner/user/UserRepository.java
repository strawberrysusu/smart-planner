package com.planner.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    @Query("select distinct coalesce(u.timezone, 'Asia/Seoul') from User u")
    java.util.List<String> reminderZones();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    @Query("select coalesce(u.sessionVersion, 0) from User u where u.id = :id and u.deletionRequestedAt is null")
    Optional<Integer> findSessionVersion(@Param("id") Long id);

}
