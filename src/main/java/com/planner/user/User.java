package com.planner.user;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// DB의 users 표 한 줄을 나타내는 클래스. 필드 하나가 열 하나다
@Entity
@Table(name = "users")
public class User {

    // 회원 번호. DB가 1, 2, 3... 순서로 알아서 붙인다
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 이메일. 비어 있을 수 없고, 같은 이메일이 두 번 들어갈 수 없다
    @Column(nullable = false, unique = true)
    private String email;

    // 비밀번호를 되돌릴 수 없게 바꾼 값. 원래 비밀번호는 어디에도 저장하지 않는다
    @Column(nullable = false)
    private String passwordHash;

    // 화면에 보여 줄 이름
    @Column(nullable = false)
    private String nickname;

    // 가입한 시각
    @Column(nullable = false)
    private LocalDateTime createdAt;

    // 설문에서 고른 상황 (Situation 의 영어 이름). 아직 설문을 안 했으면 비어 있다(null)
    @Column(length = 30)
    private String situation;

    // 설문에서 고른 쓰는 방식 (SOLO 또는 TEAM). 아직 설문을 안 했으면 비어 있다(null)
    @Column(length = 10)
    private String useType;

    // 일정 알림을 이메일로도 받을지. 비어 있으면(null) 꺼진 것으로 본다 (처음 가입하면 꺼져 있다)
    private Boolean emailNotify;

    // 로그인 판 번호. 비밀번호를 바꿀 때마다 1씩 늘어난다. 비어 있으면(null) 0 으로 본다 (이 열이 생기기 전의 회원).
    // 로그인할 때 세션에 이 번호를 적어 두고, 요청마다 DB 의 번호와 비교해서 다르면 그 세션을 끝낸다 (LoginCheckInterceptor).
    // 그래서 비밀번호를 바꾸면 다른 브라우저·기기에 남아 있던 로그인이 다음 요청에서 풀린다
    private Integer sessionVersion;

    // JPA가 DB에서 읽어 올 때 쓰는 빈 생성자. 우리가 직접 부르지는 않는다
    protected User() {
    }

    // 새 회원을 만들 때 쓰는 생성자
    public User(String email, String passwordHash, String nickname) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.nickname = nickname;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getNickname() {
        return nickname;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getSituation() {
        return situation;
    }

    public String getUseType() {
        return useType;
    }

    // 이메일 알림을 켰으면 true
    public boolean isEmailNotify() {
        return Boolean.TRUE.equals(emailNotify);
    }

    // 이메일 알림을 켜거나 끈다
    public void changeEmailNotify(boolean on) {
        this.emailNotify = on;
    }

    // 설문 결과를 적는다
    public void completeSurvey(Situation situation, UseType useType) {
        this.situation = situation.name();
        this.useType = useType.name();
    }

    // 닉네임을 바꾼다 (설정)
    public void changeNickname(String nickname) {
        this.nickname = nickname;
    }

    // 비밀번호를 바꾼다 (설정). 받는 값은 이미 되돌릴 수 없게 바꾼 값(해시)이다.
    // 로그인 판 번호도 1 올린다. 다른 곳에 남아 있던 로그인은 다음 요청에서 풀린다
    public void changePasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
        this.sessionVersion = getSessionVersion() + 1;
    }

    // 로그인 판 번호 (비어 있으면 0)
    public int getSessionVersion() {
        return sessionVersion == null ? 0 : sessionVersion;
    }

    // 상황을 바꾼다 (설정)
    public void changeSituation(Situation situation) {
        this.situation = situation.name();
    }

    // 쓰는 방식을 바꾼다 (설정)
    public void changeUseType(UseType useType) {
        this.useType = useType.name();
    }

}
