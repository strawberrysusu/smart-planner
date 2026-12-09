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

// 독립 리뷰 B5·D11: 비밀번호 바꾸기가 회원 줄을 잠그고 DB 연결을 쥔 채로 BCrypt 를 계산해서,
// 한 계정이 동시에 몇 번만 보내도 DB 연결 5개가 모두 묶여 다른 사람들의 요청까지 멈췄다.
// 이제 BCrypt 는 잠그기 전에 한다. 그래서 BCrypt 가 도는 동안에도 같은 회원 줄을 잠그는 다른 일이 기다리지 않아야 한다.
// BCrypt 가 언제 도는지 정확히 맞추려고, 비교(matches)에 들어가면 알리고 풀어 줄 때까지 기다리는 암호 도구를 끼운다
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

    // 비교(matches)에 들어가면 entered 를 알리고, release 될 때까지 기다린 뒤 진짜 BCrypt 로 비교한다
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

            // 비밀번호 바꾸기가 BCrypt 비교 중인데, 같은 회원 줄을 잠그는 닉네임 바꾸기가 기다리지 않고 바로 끝난다.
            // (예전처럼 잠근 채로 계산했다면 여기서 멈췄다가 잠금 대기 시간이 지나 실패한다)
            Future<User> rename = pool.submit(() -> settingsService.changeNickname(id, "기다리지않음"));
            assertThat(rename.get(3, TimeUnit.SECONDS).getNickname()).isEqualTo("기다리지않음");

            pausing.release.countDown();
            // 닉네임만 바뀌었고 비밀번호 해시는 그대로이므로 비밀번호 바꾸기도 된다. 두 바뀐 값이 모두 남는다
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

            // 느린 쪽이 지금 비밀번호를 확인하는 사이, 다른 탭이 같은 지금 비밀번호로 먼저 바꾼다
            assertThat(settingsService.changePassword(id, "plan-test-77", "new-pass-fast")).isTrue();

            pausing.release.countDown();
            // 느린 쪽은 확인한 해시가 이미 바뀐 것을 보고 아무것도 바꾸지 않는다 (먼저 바꾼 비밀번호가 남는다)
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
