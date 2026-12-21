// ====================================================================================
// 이 파일 한눈에 보기: User.java
// ====================================================================================
// [한마디로]
// 회원 한 명의 정보를 담는 카드예요. DB의 users 표(회원 명단)에서 한 줄이 이 카드 한 장이고,
// 카드의 칸(필드) 하나가 표의 열(세로 칸) 하나예요. 엔티티(Entity)는 식당 비유로
// "창고 장부의 한 줄을 자바로 옮겨 적은 카드"예요.
//
// [왜 필요한가요]
// 이 카드가 없으면 서버가 회원의 이메일, 비밀번호, 닉네임 같은 정보를 자바 안에서 다룰 수 없어요.
// 이 파일이 있어서 "닉네임을 바꾼다"가 DB에 SQL 을 직접 쓰지 않고도 메서드 하나로 끝나요.
//
// [사이트에서 언제 실행되나요]
// 가입할 때 새 카드가 만들어져 저장되고, 로그인, 설문 제출, 설정(닉네임, 비밀번호, 상황, 쓰는 방식,
// 이메일 알림)을 바꿀 때 카드의 칸이 바뀌어요. 기기에 저장하는 할 일·고정 메모의 키도 처음 한 번 적어요.
//
// [앞뒤로 이어지는 파일]
// AuthService, SurveyService, SettingsService(주방) → UserRepository(창고 담당) → 이 파일
// 이 파일은 같은 폴더의 Situation, UseType 의 값을 받아서 영어 이름만 적어 둬요.
//
// [이 파일에 나오는 낯선 말]
// - JPA(하이버네이트): 자바 객체와 DB 표를 이어 주는 도구예요. SQL 을 직접 쓰지 않아도 저장하고
//   꺼낼 수 있어요.
// - @Entity: "이 클래스는 DB 표와 이어진다"는 이름표예요. 객체 하나가 표의 한 줄이에요.
// - @Id, @GeneratedValue: 기본 키라는 표시와, 번호를 DB 가 알아서 붙인다는 표시예요.
// - @Column: 열의 조건을 적는 표시예요. nullable = false 는 "비워 둘 수 없음",
//   unique = true 는 "겹칠 수 없음"이에요.
// - 해시(hash): 원래 값으로 되돌릴 수 없게 바꾼 값이에요. 비밀번호를 이렇게 바꿔서 저장해요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.user 폴더(패키지)에 있어요. 회원 한 명에 대한 것들을 모아 둔 곳이에요.
package com.planner.user;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - LocalDateTime: "2026년 12월 11일 14시 30분" 같은 날짜와 시각을 담는 자바 기본 도구
// - Column, Entity, Id, Table: DB 표와 이어 주는 이름표들(@Column, @Entity, @Id, @Table)
// - GeneratedValue, GenerationType: 번호를 DB가 알아서 붙이게 하는 이름표와 그 방식 목록
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;

import com.fasterxml.jackson.annotation.JsonIgnore;

import com.planner.spoon.SpoonPolicy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// DB의 users 표 한 줄을 나타내는 클래스. 필드 하나가 열 하나다
//
// @Entity: 스프링(JPA)이 이 이름표를 보면 "이 클래스는 DB 표와 이어진다"고 알고,
// 이 카드를 저장하고 꺼내는 일을 대신 해 줘요. 이 이름표를 떼면 DB와 이어지지 않아요.
@Entity
// @Table(name = "users"): 이어지는 표의 이름이 users 라는 표시예요.
@Table(name = "users")
// (문법) 클래스는 설계도, 필드는 객체가 가진 칸이에요. private 은 "이 클래스 안에서만 쓸 수 있음"이에요.
public class User {

    // 난수를 만드는 도구만 함께 써요. 회원별 키는 아래 localKey에 각자 따로 보관해요.
    private static final SecureRandom RANDOM = new SecureRandom();

    // 회원 번호. DB가 1, 2, 3... 순서로 알아서 붙인다
    //
    // @Id: 이 칸이 줄마다 겹치지 않는 번호(기본 키)라는 표시예요.
    // @GeneratedValue(strategy = GenerationType.IDENTITY): 번호는 우리가 정하지 않고 DB가 붙인다는 표시예요.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 이메일. 비어 있을 수 없고, 같은 이메일이 두 번 들어갈 수 없다
    // (로그인할 때 아이디처럼 쓰여요.)
    @Column(nullable = false, unique = true)
    private String email;

    // 비밀번호를 되돌릴 수 없게 바꾼 값. 원래 비밀번호는 어디에도 저장하지 않는다
    // 그래서 DB가 새어 나가도 원래 비밀번호는 알 수 없어요.
    @Column(nullable = false)
    private String passwordHash;

    // 화면에 보여 줄 이름
    @Column(nullable = false)
    private String nickname;

    // 가입한 시각
    @Column(nullable = false)
    private LocalDateTime createdAt;

    // 설문에서 고른 상황 (Situation 의 영어 이름). 아직 설문을 안 했으면 비어 있다(null)
    // length = 30 은 이 칸에 들어갈 글자 수의 한도예요. (예: "SHIFT_WORKER")
    @Column(length = 30)
    private String situation;

    // 설문에서 고른 쓰는 방식 (SOLO 또는 TEAM). 아직 설문을 안 했으면 비어 있다(null)
    @Column(length = 10)
    private String useType;

    // 일정 알림을 이메일로도 받을지. 비어 있으면(null) 꺼진 것으로 본다 (처음 가입하면 꺼져 있다)
    // Boolean 은 true/false 에 더해 "비어 있음"(null)도 담을 수 있는 칸이에요.
    private Boolean emailNotify;

    @Column(length = 64)
    private String timezone;

    public java.time.ZoneId zone() {
        return timezone == null ? com.planner.config.TimeConfig.ZONE : java.time.ZoneId.of(timezone);
    }

    public void changeTimezone(String timezone) {
        this.timezone = timezone;
    }

    private Integer sessionVersion;

    // '기타' 라벨의 보상. null이면 기본값
    private Integer otherSpoonReward;

    @JsonIgnore
    @Column(name = "local_key", length = 44)
    private String localKey;

    @Column(name = "email_verified")
    private Boolean emailVerified;

    @Column(name = "deletion_requested_at")
    private LocalDateTime deletionRequestedAt;

    @Column(name = "deletion_scheduled_for")
    private LocalDateTime deletionScheduledFor;

    // JPA가 DB에서 읽어 올 때 쓰는 빈 생성자. 우리가 직접 부르지는 않는다
    // (protected 는 같은 폴더와 물려받은 클래스에서만 부를 수 있다는 표시라서 바깥에서는 못 불러요.)
    protected User() {
    }

    // 새 회원을 만들 때 쓰는 생성자
    // 가입할 때 이메일, 비밀번호를 해시로 바꾼 값, 닉네임을 받아서 카드에 적어요.
    public User(String email, String passwordHash, String nickname) {
        // (문법) this.email 은 "이 카드의 email 칸"이고, 오른쪽 email 은 받아 온 값이에요.
        this.email = email;
        this.passwordHash = passwordHash;
        this.nickname = nickname;
        // 가입한 시각은 받지 않고 지금 시각(LocalDateTime.now())을 적어요.
        this.createdAt = LocalDateTime.now();
        this.emailVerified = true;
    }

    // AuthService가 이 회원의 DB 행을 잠근 뒤 호출해요. 재로그인하거나 비밀번호를 바꿔도
    // 같은 키가 있어야 전에 저장한 글을 읽을 수 있어서 비어 있을 때만 만들어요.
    public String ensureLocalKey() {
        if (localKey == null) {
            // SecureRandom이 예측하기 어렵게 32바이트(256비트)를 채워요.
            // Base64는 이 값을 글자 44개로 옮겨 적는 방식이에요. 누구나 원래 바이트로 바꿀 수 있어
            // 이 문자열도 비밀이에요. DB나 백업에 접근할 수 있는 사람에게는 키가 보일 수 있어요.
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            localKey = Base64.getEncoder().encodeToString(bytes);
        }
        return localKey;
    }

    // 아래 getXxx 메서드들은 카드의 칸을 읽어 가는 창구예요. 칸이 private 이라서
    // 다른 클래스는 메서드를 통해 읽어요.
    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    // 비밀번호를 해시로 바꾼 값을 읽어요. 로그인 때 입력한 비밀번호와 맞는지 견줄 때 써요.
    public String getPasswordHash() {
        return passwordHash;
    }

    // 화면에 보여 줄 닉네임을 읽어요.
    public String getNickname() {
        return nickname;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    // 설문에서 고른 상황의 영어 이름을 읽어요. 설문 전이면 null 이에요.
    public String getSituation() {
        return situation;
    }

    public String getUseType() {
        return useType;
    }

    // 이메일 알림을 켰으면 true
    public boolean isEmailNotify() {
        // 칸이 비어 있으면(null) 꺼진 것으로 보려고 "true 와 같은가"로 물어요.
        // null 이어도 오류 없이 false 가 돌아와요.
        return Boolean.TRUE.equals(emailNotify);
    }

    // 이메일 알림을 켜거나 끈다
    public void changeEmailNotify(boolean on) {
        this.emailNotify = on;
    }

    // 설문 결과를 적는다
    public void completeSurvey(Situation situation, UseType useType) {
        // 카드에는 enum 값 자체가 아니라 영어 이름 글자(name())를 적어요. 예: STUDENT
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
        // 지금 판 번호(비어 있으면 0)에 1 을 더해서 새 판 번호로 적어요.
        invalidateSessions();
    }

    public void invalidateSessions() {
        this.sessionVersion = getSessionVersion() + 1;
    }

    // 로그인 판 번호 (비어 있으면 0)
    public int getSessionVersion() {
        // (문법) 조건 ? A : B 는 "조건이 맞으면 A, 아니면 B"예요. 비어 있으면(null) 0 을 돌려줘요.
        return sessionVersion == null ? 0 : sessionVersion;
    }

    public boolean isEmailVerified() {
        return !Boolean.FALSE.equals(emailVerified);
    }

    // 상황을 바꾼다 (설정)
    public void changeSituation(Situation situation) {
        this.situation = situation.name();
    }

    public int getOtherSpoonReward() {
        return SpoonPolicy.ruleOf(SpoonPolicy.OTHER_LABEL).rewardOf(otherSpoonReward);
    }

    public void changeOtherSpoonReward(int otherSpoonReward) {
        this.otherSpoonReward = otherSpoonReward;
    }

    // 쓰는 방식을 바꾼다 (설정)
    public void changeUseType(UseType useType) {
        this.useType = useType.name();
    }

    public LocalDateTime getDeletionRequestedAt() {
        return deletionRequestedAt;
    }

    public LocalDateTime getDeletionScheduledFor() {
        return deletionScheduledFor;
    }

    public boolean isDeletionPending() {
        return deletionRequestedAt != null;
    }

    public void requestDeletion(LocalDateTime now, LocalDateTime scheduledFor) {
        if (deletionRequestedAt == null) {
            deletionRequestedAt = now;
            deletionScheduledFor = scheduledFor;
            invalidateSessions();
        }
    }

}
