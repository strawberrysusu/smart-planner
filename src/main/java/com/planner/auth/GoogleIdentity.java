package com.planner.auth;

import com.planner.user.User;
import jakarta.persistence.*;

/** Google이 서명한 sub와 플래너 회원을 연결한다. 이메일은 연결 키가 아니다. */
@Entity
@Table(name = "google_identities", uniqueConstraints = {
        @UniqueConstraint(name = "uk_google_identity_subject", columnNames = "google_subject"),
        @UniqueConstraint(name = "uk_google_identity_user", columnNames = "user_id")})
public class GoogleIdentity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // VARBINARY: MySQL 기본 문자 정렬 규칙에 관계없이 sub의 대소문자까지 구분한다.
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
