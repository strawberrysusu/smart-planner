package com.planner.auth;

import com.planner.user.User;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "google_account_pairs", uniqueConstraints = {
        @UniqueConstraint(name = "uk_google_pair_primary", columnNames = "primary_user_id"),
        @UniqueConstraint(name = "uk_google_pair_alternate", columnNames = "alternate_user_id")})
class GoogleAccountPair {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "primary_user_id", nullable = false, updatable = false)
    private User primaryUser;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "alternate_user_id", nullable = false, updatable = false)
    private User alternateUser;

    protected GoogleAccountPair() {}

    GoogleAccountPair(User primaryUser, User alternateUser) {
        this.primaryUser = primaryUser;
        this.alternateUser = alternateUser;
    }

    Long id() { return id; }
    User primary() { return primaryUser; }
    User alternate() { return alternateUser; }
}
