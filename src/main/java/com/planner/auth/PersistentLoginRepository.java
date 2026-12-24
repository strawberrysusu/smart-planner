package com.planner.auth;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface PersistentLoginRepository extends JpaRepository<PersistentLogin, String> {
    @Query("""
            select p from PersistentLogin p, User u where p.tokenHash = :hash and p.expiresAt > :now
            and u.id = p.userId and coalesce(u.sessionVersion, 0) = p.sessionVersion
            and u.deletionRequestedAt is null
            """)
    Optional<PersistentLogin> valid(String hash, Instant now);

    // UPDATE only. A late activity request can never reinsert a revoked credential or shorten its life.
    @Modifying
    @Query("""
            update PersistentLogin p set p.expiresAt = :deadline where p.tokenHash = :hash
            and p.expiresAt > :now and p.expiresAt <= :renewBefore and exists
            (select u.id from User u where u.id = p.userId and coalesce(u.sessionVersion, 0) = p.sessionVersion
            and u.deletionRequestedAt is null)
            """)
    int renew(String hash, Instant now, Instant deadline, Instant renewBefore);

    @Modifying
    @Query("delete from PersistentLogin p where p.tokenHash = :hash")
    void revoke(String hash);

    @Modifying
    @Query("delete from PersistentLogin p where p.userId = :userId")
    void revokeAll(long userId);

    @Modifying
    @Query("delete from PersistentLogin p where p.expiresAt <= :now")
    int purge(Instant now);
}
