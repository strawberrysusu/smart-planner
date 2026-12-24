package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.planner.config.TimeConfig;
import com.planner.notification.ReminderMailer;

// 스프링 없이 서비스를 직접 만들어 IP별 메일 한도만 본다
class SignupMailLimitTests {

    private static final String SCHOOL = "198.51.100.10";
    private static final String HOME = "198.51.100.20";

    private static final class MovingClock extends Clock {
        private Instant now = Instant.parse("2026-12-24T00:00:00Z");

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
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private SignupVerificationService service;
    private int people;

    @AfterEach
    void close() {
        service.close();
    }

    private void limits(int burst, int daily) {
        service = new SignupVerificationService(new ReminderMailer(
                new DefaultListableBeanFactory().getBeanProvider(JavaMailSender.class), false, "", true),
                encoder, clock, burst, daily);
    }

    private boolean request(String email, String ip) {
        return service.request(email, "plan-test-77", "가입", ip);
    }

    private boolean newPersonFrom(String ip) {
        return request("person" + people++ + "@example.com", ip);
    }

    @Test
    void eachAddressHasAShortLimitAndADailyLimit() {
        limits(3, 5);
        for (int i = 0; i < 3; i++) {
            assertThat(newPersonFrom(SCHOOL)).isTrue();
        }
        assertThat(newPersonFrom(SCHOOL)).isFalse();
        assertThat(newPersonFrom(HOME)).isTrue();

        clock.advance(Duration.ofMinutes(10));
        assertThat(newPersonFrom(SCHOOL)).isTrue();
        assertThat(newPersonFrom(SCHOOL)).isTrue();
        assertThat(newPersonFrom(SCHOOL)).isFalse();
        clock.advance(Duration.ofMinutes(10));
        assertThat(newPersonFrom(SCHOOL)).isFalse();
        assertThat(newPersonFrom(HOME)).isTrue();

        clock.advance(Duration.ofHours(24));
        assertThat(newPersonFrom(SCHOOL)).isTrue();
    }

    @Test
    void requestsThatSendNoMailAreNotCounted() {
        limits(6, 6);
        for (int i = 0; i < 5; i++) {
            assertThat(request("same@example.com", SCHOOL)).isTrue();
            assertThat(request("same@example.com", SCHOOL)).as("1분 안에 다시 누름").isFalse();
            clock.advance(Duration.ofMinutes(1));
        }
        assertThat(request("same@example.com", SCHOOL)).as("이메일 하나의 한도").isFalse();
        assertThat(newPersonFrom(SCHOOL)).isTrue();
        assertThat(newPersonFrom(SCHOOL)).isFalse();
    }

    @Test
    void anAddressOverItsLimitDoesNotUseUpThePersonsOwnLimit() {
        limits(1, 10);
        assertThat(newPersonFrom(SCHOOL)).isTrue();
        for (int i = 0; i < 6; i++) {
            assertThat(request("late@example.com", SCHOOL)).isFalse();
        }
        assertThat(request("late@example.com", HOME)).isTrue();
    }

    @Test
    void aDailyRefusalGivesTheShortLimitBack() {
        limits(1, 1);
        assertThat(newPersonFrom(SCHOOL)).isTrue();
        clock.advance(Duration.ofHours(24).minusMinutes(5));
        assertThat(newPersonFrom(SCHOOL)).isFalse();
        clock.advance(Duration.ofMinutes(5));
        assertThat(newPersonFrom(SCHOOL)).isTrue();
    }

    @Test
    void aMailThatCouldNotBeQueuedIsNotCounted() throws Exception {
        CountDownLatch gate = new CountDownLatch(1);
        ReminderMailer stuck = new ReminderMailer(
                new DefaultListableBeanFactory().getBeanProvider(JavaMailSender.class), false, "", true) {
            @Override
            public void sendSignupCode(String to, String code) {
                try {
                    gate.await();
                } catch (InterruptedException closed) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        service = new SignupVerificationService(stuck, encoder, clock, 1, 1);
        // 보내는 중인 2통과 대기 64통을 서로 다른 주소로 채워 다음 메일이 들어갈 자리를 없앤다
        for (int i = 0; i < 66; i++) {
            assertThat(newPersonFrom("203.0.113." + i)).isTrue();
        }
        assertThat(newPersonFrom(SCHOOL)).isFalse();

        gate.countDown();
        boolean sent = false;
        for (int i = 0; i < 500 && !sent; i++) {
            sent = newPersonFrom(SCHOOL);
            if (!sent) Thread.sleep(10);
        }
        assertThat(sent).isTrue();
        assertThat(newPersonFrom(SCHOOL)).isFalse();
    }

    @Test
    void signupCountsTheCallersAddressAndKeepsTheUsualAnswer() {
        limits(1, 1);
        AuthService nobodyYet = new AuthService(null, encoder) {
            @Override
            public boolean emailExists(String email) {
                return false;
            }
        };
        AuthController controller = new AuthController(nobodyYet, null, clock, Duration.ofMinutes(30), null, service);

        assertThat(controller.signup(form("one@example.com"), from(SCHOOL)).getStatusCode().value()).isEqualTo(200);
        var refused = controller.signup(form("two@example.com"), from(SCHOOL));
        assertThat(refused.getStatusCode().value()).isEqualTo(429);
        assertThat(refused.getBody()).isEqualTo(new MessageResponse("요청이 너무 많습니다. 잠시 후 다시 시도해 주세요."));
        assertThat(controller.signup(form("two@example.com"), from(HOME)).getStatusCode().value()).isEqualTo(200);
    }

    private static SignupRequest form(String email) {
        return new SignupRequest(email, "plan-test-77", "가입");
    }

    private static MockHttpServletRequest from(String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(ip);
        return request;
    }
}
