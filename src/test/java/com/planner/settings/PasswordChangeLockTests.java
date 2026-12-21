package com.planner.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.planner.auth.AuthService;
import com.planner.auth.LoginSession;
import com.planner.label.LabelRepository;
import com.planner.label.PresetLabelRepository;
import com.planner.settings.SettingsService.PasswordChange;
import com.planner.support.TestAccounts;
import com.planner.user.User;
import com.planner.user.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class PasswordChangeLockTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private LabelRepository labelRepository;

    @Autowired
    private PresetLabelRepository presetLabelRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private SettingsService settingsService;

    @Autowired
    private AuthService auth;

    @Autowired
    private SettingsController controller;

    private static final class PausingEncoder implements PasswordEncoder {
        private final PasswordEncoder real;
        private final CountDownLatch entered = new CountDownLatch(1);
        private final CountDownLatch release = new CountDownLatch(1);

        PausingEncoder(PasswordEncoder real) {
            this.real = real;
        }

        @Override
        public String encode(CharSequence rawPassword) {
            return real.encode(rawPassword);
        }

        @Override
        public boolean matches(CharSequence rawPassword, String encodedPassword) {
            entered.countDown();
            try {
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return real.matches(rawPassword, encodedPassword);
        }
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    @Test
    void sameAccountIsNotBlockedWhileBCryptRuns() throws Exception {
        long id = userIdOf(TestAccounts.surveyed(mvc, "pw-lock-a@example.com", "처음", "STUDENT", "SOLO"));
        PausingEncoder pausing = new PausingEncoder(passwordEncoder);
        SettingsService slow = new SettingsService(userRepository, labelRepository, presetLabelRepository, pausing,
                transactionTemplate);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<PasswordChange> change = pool.submit(() -> slow.tryChangePassword(id, "plan-test-77", "new-pass-x").outcome());
            assertThat(pausing.entered.await(10, TimeUnit.SECONDS)).isTrue();

            Future<User> rename = pool.submit(() -> settingsService.changeNickname(id, "기다리지않음"));
            assertThat(rename.get(3, TimeUnit.SECONDS).getNickname()).isEqualTo("기다리지않음");

            pausing.release.countDown();
            assertThat(change.get(20, TimeUnit.SECONDS)).isEqualTo(PasswordChange.CHANGED);
            User user = userRepository.findById(id).orElseThrow();
            assertThat(user.getNickname()).isEqualTo("기다리지않음");
            assertThat(passwordEncoder.matches("new-pass-x", user.getPasswordHash())).isTrue();
        } finally {
            pausing.release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void logoutAllRevokesEvenTheSessionChangingItsPassword() throws Exception {
        var session = TestAccounts.surveyed(mvc, "pw-logout-all@example.com", "기기", "STUDENT", "SOLO");
        long id = userIdOf(session);
        int version = LoginSession.getSessionVersion(session);
        session.setAttribute(LoginSession.PENDING_VERSION, version + 1);
        PausingEncoder pausing = new PausingEncoder(passwordEncoder);
        SettingsService slow = new SettingsService(userRepository, labelRepository, presetLabelRepository, pausing,
                transactionTemplate);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<PasswordChange> change = pool.submit(() ->
                    slow.tryChangePassword(id, TestAccounts.PASSWORD, "new-pass-stale", version).outcome());
            assertThat(pausing.entered.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(auth.logoutAll(id, version)).isTrue();
            assertThat(auth.logoutAll(id, version)).isFalse();
            mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
            assertThat(session.isInvalid()).isTrue();

            pausing.release.countDown();
            assertThat(change.get(20, TimeUnit.SECONDS)).isEqualTo(PasswordChange.SESSION_ENDED);
            assertThat(auth.login("pw-logout-all@example.com", TestAccounts.PASSWORD)).isNotNull();
        } finally {
            pausing.release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void logoutDuringSessionRotationDoesNotReviveTheSessionOrLoseTheNewPassword() throws Exception {
        String email = "pw-rotate-logout@example.com";
        var session = TestAccounts.surveyed(mvc, email, "기기", "STUDENT", "SOLO");
        var request = new MockHttpServletRequest() {
            @Override public String changeSessionId() {
                LoginSession.end(session);
                throw new IllegalStateException("Session ended");
            }
        };
        request.setSession(session);
        LoginSession.authenticate(request, new LoginSession.Principal(userIdOf(session),
                LoginSession.getSessionVersion(session), null, session, false));
        var response = controller.password(new SettingsResponses.PasswordRequest(TestAccounts.PASSWORD, "new-pass-rotate"),
                request, new MockHttpServletResponse());
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(session.isInvalid()).isTrue();
        assertThat(auth.login(email, "new-pass-rotate")).isNotNull();
    }

    @Test
    void passwordChangedElsewhereDuringTheCheckIsNotOverwritten() throws Exception {
        long id = userIdOf(TestAccounts.surveyed(mvc, "pw-lock-b@example.com", "둘", "STUDENT", "SOLO"));
        PausingEncoder pausing = new PausingEncoder(passwordEncoder);
        SettingsService slow = new SettingsService(userRepository, labelRepository, presetLabelRepository, pausing,
                transactionTemplate);
        ExecutorService pool = Executors.newFixedThreadPool(1);
        try {
            Future<PasswordChange> change = pool.submit(() -> slow.tryChangePassword(id, "plan-test-77", "new-pass-slow").outcome());
            assertThat(pausing.entered.await(10, TimeUnit.SECONDS)).isTrue();

            assertThat(settingsService.changePassword(id, "plan-test-77", "new-pass-fast")).isTrue();

            pausing.release.countDown();
            assertThat(change.get(20, TimeUnit.SECONDS)).isEqualTo(PasswordChange.CHANGED_ELSEWHERE);
            String hash = userRepository.findById(id).orElseThrow().getPasswordHash();
            assertThat(passwordEncoder.matches("new-pass-fast", hash)).isTrue();
            assertThat(passwordEncoder.matches("new-pass-slow", hash)).isFalse();
        } finally {
            pausing.release.countDown();
            pool.shutdownNow();
        }
    }

}
