package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

import com.planner.config.TimeConfig;

class LoginAttemptLimiterTests {

    private static final class MovingClock extends Clock {
        private Instant now = Instant.parse("2026-12-09T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return TimeConfig.ZONE;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private final MovingClock clock = new MovingClock();
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock);

    @Test
    void sameEmailIsBlockedAfterFiveAttemptsUntilWindowEnds() {
        for (int i = 0; i < LoginAttemptLimiter.EMAIL_LIMIT; i++) {
            assertThat(limiter.checkAndCount("a@example.com", "1.1.1." + i)).isNull();
            clock.advance(Duration.ofMinutes(1));
        }

        Duration wait = limiter.checkAndCount("a@example.com", "9.9.9.9");
        assertThat(wait).isEqualTo(Duration.ofMinutes(10));

        assertThat(limiter.checkAndCount("b@example.com", "9.9.9.9")).isNull();

        clock.advance(Duration.ofMinutes(9).plusSeconds(59));
        assertThat(limiter.checkAndCount("a@example.com", "9.9.9.9")).isEqualTo(Duration.ofSeconds(1));
        clock.advance(Duration.ofSeconds(1));
        assertThat(limiter.checkAndCount("a@example.com", "9.9.9.9")).isNull();
    }

    @Test
    void sameIpIsBlockedAfterTheIpLimitWithDifferentEmails() {
        for (int i = 0; i < LoginAttemptLimiter.IP_LIMIT; i++) {
            assertThat(limiter.checkAndCount("user" + i + "@example.com", "2.2.2.2")).isNull();
        }

        assertThat(limiter.checkAndCount("new@example.com", "2.2.2.2")).isEqualTo(LoginAttemptLimiter.WINDOW);
        assertThat(limiter.checkAndCount("new@example.com", "3.3.3.3")).isNull();
    }

    @Test
    void classroomTyposBelowTheIpLimitDoNotBlockOthers() {
        for (int i = 0; i < 20; i++) {
            assertThat(limiter.checkAndCount("typo" + i + "@example.com", "8.8.8.8")).isNull();
        }
        assertThat(limiter.checkAndCount("innocent@example.com", "8.8.8.8")).isNull();
        assertThat(LoginAttemptLimiter.IP_LIMIT).isEqualTo(100);
    }

    @Test
    void successClearsEmailAndDoesNotCountTowardIp() {
        for (int i = 0; i < LoginAttemptLimiter.EMAIL_LIMIT - 1; i++) {
            limiter.checkAndCount("c@example.com", "4.4.4.4");
        }
        limiter.checkAndCount("c@example.com", "4.4.4.4");
        limiter.loginSucceeded("c@example.com", "4.4.4.4");
        for (int i = 0; i < LoginAttemptLimiter.EMAIL_LIMIT; i++) {
            assertThat(limiter.checkAndCount("c@example.com", "4.4.4.4")).isNull();
        }

        for (int i = 0; i < LoginAttemptLimiter.IP_LIMIT * 3; i++) {
            String email = "member" + i + "@example.com";
            assertThat(limiter.checkAndCount(email, "5.5.5.5")).isNull();
            limiter.loginSucceeded(email, "5.5.5.5");
        }
    }

    @Test
    void veryLongEmailsShareOneRecord() {
        String base = "x".repeat(100);
        for (int i = 0; i < LoginAttemptLimiter.EMAIL_LIMIT; i++) {
            limiter.checkAndCount(base + i + "@example.com", "6.6.6." + i);
        }
        assertThat(limiter.checkAndCount(base + "zzz@example.com", "7.7.7.7")).isNotNull();
    }

}
