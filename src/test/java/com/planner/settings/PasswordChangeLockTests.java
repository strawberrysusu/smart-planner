package com.planner.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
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
