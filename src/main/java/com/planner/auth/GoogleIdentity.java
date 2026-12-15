package com.planner.auth;

import com.planner.user.User;
import jakarta.persistence.*;

@Entity
@Table(name = "google_identities", uniqueConstraints = {
        @UniqueConstraint(name = "uk_google_identity_subject", columnNames = "google_subject"),
        @UniqueConstraint(name = "uk_google_identity_user", columnNames = "user_id")})
public class GoogleIdentity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "google_subject", nullable = false, updatable = false, length = 255)
    private byte[] subject;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    protected GoogleIdentity() {}

    GoogleIdentity(byte[] subject, User user) {
        this.subject = subject.clone();
        this.user = user;
    }
}
