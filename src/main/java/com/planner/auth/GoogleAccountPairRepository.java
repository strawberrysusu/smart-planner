package com.planner.auth;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface GoogleAccountPairRepository extends JpaRepository<GoogleAccountPair, Long> {
    @Query("""
            select p from GoogleAccountPair p join fetch p.primaryUser join fetch p.alternateUser
            where p.primaryUser.id = :id or p.alternateUser.id = :id
            """)
    Optional<GoogleAccountPair> forMember(@Param("id") long id);

    boolean existsByAlternateUser_Id(long id);
}
