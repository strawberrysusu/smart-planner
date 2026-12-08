package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

import com.planner.config.TimeConfig;

// 로그인 시도 제한의 규칙만 따로 확인한다. 스프링 없이, 손으로 시각을 움직이는 시계를 쓴다
class LoginAttemptLimiterTests {

    // 테스트에서 시각을 마음대로 앞으로 돌릴 수 있는 시계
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

        // 다른 IP 에서 와도 같은 이메일이면 막힌다. 첫 시도에서 15분이 지날 때까지(지금은 5분 지남 → 10분 남음)
        Duration wait = limiter.checkAndCount("a@example.com", "9.9.9.9");
        assertThat(wait).isEqualTo(Duration.ofMinutes(10));

        // 다른 이메일은 막히지 않는다
        assertThat(limiter.checkAndCount("b@example.com", "9.9.9.9")).isNull();

        // 막혀 있는 동안의 시도는 세지 않으므로, 첫 시도에서 15분이 지나면 바로 풀린다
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

        // 같은 IP 에서는 처음 보는 이메일도 막힌다
        assertThat(limiter.checkAndCount("new@example.com", "2.2.2.2")).isEqualTo(LoginAttemptLimiter.WINDOW);
        // 다른 IP 는 그대로 된다
        assertThat(limiter.checkAndCount("new@example.com", "3.3.3.3")).isNull();
    }

    // 독립 리뷰 A3·D7: 한 IP 에서 여러 사람이 한 번씩 틀린 것(반 전체의 오타)이 20번 쌓여도 다른 사람은 막히지 않는다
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
        // 4번 틀리고 5번째에 성공 → 이메일 횟수가 지워진다
        for (int i = 0; i < LoginAttemptLimiter.EMAIL_LIMIT - 1; i++) {
            limiter.checkAndCount("c@example.com", "4.4.4.4");
        }
        limiter.checkAndCount("c@example.com", "4.4.4.4");
        limiter.loginSucceeded("c@example.com", "4.4.4.4");
        for (int i = 0; i < LoginAttemptLimiter.EMAIL_LIMIT; i++) {
            assertThat(limiter.checkAndCount("c@example.com", "4.4.4.4")).isNull();
        }

        // 학원처럼 한 IP 에서 여러 사람이 로그인에 성공하는 것은 몇 번이든 막히지 않는다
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
            // 앞 100자가 같으면 같은 이메일로 센다 (100자가 넘는 이메일은 가입할 수 없다)
            limiter.checkAndCount(base + i + "@example.com", "6.6.6." + i);
        }
        assertThat(limiter.checkAndCount(base + "zzz@example.com", "7.7.7.7")).isNotNull();
    }

}
