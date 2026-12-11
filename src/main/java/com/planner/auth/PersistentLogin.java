package com.planner.auth;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/** One device credential. Neither this table nor an HttpSession contains the bearer secret. */
@Entity
@Table(name = "persistent_logins", indexes = @Index(name = "idx_persistent_logins_expiry", columnList = "expires_at"))
public class PersistentLogin {
    @Id
    @Column(name = "token_hash", length = 64, nullable = false, updatable = false)
    private String tokenHash;
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;
    @Column(name = "session_version", nullable = false, updatable = false)
    private int sessionVersion;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected PersistentLogin() {}

    PersistentLogin(String tokenHash, Long userId, int sessionVersion, Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.userId = userId;
        this.sessionVersion = sessionVersion;
        this.expiresAt = expiresAt;
    }

    public Instant expiresAt() { return expiresAt; }
    public Long userId() { return userId; }
    public int sessionVersion() { return sessionVersion; }
}
