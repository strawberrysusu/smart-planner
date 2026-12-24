package com.planner.auth;

import com.planner.user.User;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "social_identities", uniqueConstraints = {
        @UniqueConstraint(name = "uk_social_subject", columnNames = {"provider", "provider_subject"}),
        @UniqueConstraint(name = "uk_social_user", columnNames = {"user_id", "provider"})})
public class SocialIdentity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false, length = 8)
    private String provider;

    @Column(name = "provider_subject", nullable = false, updatable = false, length = 255)
    private byte[] subject;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    protected SocialIdentity() {}

    SocialIdentity(String provider, byte[] subject, User user) {
        this.provider = provider;
        this.subject = subject.clone();
        this.user = user;
    }
}
