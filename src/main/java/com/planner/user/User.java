package com.planner.user;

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

@Entity
@Table(name = "users")
public class User {

    private static final SecureRandom RANDOM = new SecureRandom();

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private String nickname;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(length = 30)
    private String situation;

    @Column(length = 10)
    private String useType;

    private Boolean goalsShared;

    private Boolean emailNotify;
    private Boolean summaryEnabled;
    private Boolean summaryPreviousDay;
    private Integer summaryMinute;

    public boolean summaryEnabled() { return !Boolean.FALSE.equals(summaryEnabled); }
    public boolean summaryPreviousDay() { return !Boolean.FALSE.equals(summaryPreviousDay); }
    public int summaryMinute() { return summaryMinute == null ? 21 * 60 : summaryMinute; }

    public void changeSummary(boolean enabled, boolean previousDay, int minute) {
        summaryEnabled = enabled;
        summaryPreviousDay = previousDay;
        summaryMinute = minute;
    }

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

    protected User() {
    }

    public User(String email, String passwordHash, String nickname) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.nickname = nickname;
        this.createdAt = LocalDateTime.now();
        this.emailVerified = true;
    }

    // 간편 가입은 이름을 묻지 않는다. 모두 같은 이름이면 팀에서 구분할 수 없어 숫자를 붙인다.
    public static String temporaryNickname() {
        return "플래너 회원 " + (1000 + RANDOM.nextInt(9000));
    }

    public String ensureLocalKey() {
        if (localKey == null) {
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            localKey = Base64.getEncoder().encodeToString(bytes);
        }
        return localKey;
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

    public boolean isEmailNotify() {
        return Boolean.TRUE.equals(emailNotify);
    }

    public void changeEmailNotify(boolean on) {
        this.emailNotify = on;
    }

    public void completeSurvey(Situation situation, UseType useType) {
        this.situation = situation.name();
        this.useType = useType.name();
    }

    public void changeNickname(String nickname) {
        this.nickname = nickname;
    }

    public void changePasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
        invalidateSessions();
    }

    public void invalidateSessions() {
        this.sessionVersion = getSessionVersion() + 1;
    }

    public void logoutAllDevices() {
        // 진행 중인 비밀번호 변경이 PENDING_VERSION으로 예약한 다음 번호도 무효화한다.
        this.sessionVersion = getSessionVersion() + 2;
    }

    public int getSessionVersion() {
        return sessionVersion == null ? 0 : sessionVersion;
    }

    public boolean isEmailVerified() {
        return !Boolean.FALSE.equals(emailVerified);
    }

    public void changeSituation(Situation situation) {
        this.situation = situation.name();
    }

    public int getOtherSpoonReward() {
        return SpoonPolicy.ruleOf(SpoonPolicy.OTHER_LABEL).rewardOf(otherSpoonReward);
    }

    public void changeOtherSpoonReward(int otherSpoonReward) {
        this.otherSpoonReward = otherSpoonReward;
    }

    public boolean isGoalsShared() {
        return Boolean.TRUE.equals(goalsShared);
    }

    public void changeGoalsShared(boolean shared) {
        this.goalsShared = shared;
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
            logoutAllDevices();
        }
    }

    public void cancelDeletion() {
        deletionRequestedAt = null;
        deletionScheduledFor = null;
        logoutAllDevices();
    }

}
