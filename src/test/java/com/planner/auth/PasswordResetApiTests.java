package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.InstantSource;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.planner.account.AccountDeletionService;
import com.planner.user.UserRepository;

@SpringBootTest(properties = "planner.mail.enabled=true")
@AutoConfigureMockMvc(printOnlyOnFailure = false, print = org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint.NONE)
@AutoConfigureTestDatabase
class PasswordResetApiTests {
    private static final String BASE = "/api/auth/password-reset/";
    private static final String NEW = "new-plan-test-519";

    @TestConfiguration(proxyBeanMethods = false)
    static class Fixture {
        volatile Instant now = Instant.parse("2030-01-01T00:00:00Z");
        @Bean @Primary Clock testClock() { return ((InstantSource) () -> now).withZone(ZoneOffset.UTC); }
        @Bean FakeSender sender() { return new FakeSender(); }
        void advance(int seconds) { now = now.plusSeconds(seconds); }
    }

    static class FakeSender extends JavaMailSenderImpl {
        volatile SimpleMailMessage last;
        @Override public void send(SimpleMailMessage... messages) {
            last = messages[0];
            if (last.getTo()[0].startsWith("fail@")) throw new MailSendException("simulated failure");
        }
    }

    @Autowired MockMvc mvc;
    @Autowired Fixture time;
    @Autowired FakeSender sender;
    @Autowired AuthService auth;
    @Autowired UserRepository users;
    @Autowired PasswordResetService resets;
    @Autowired AccountDeletionService deletions;

    private ResultActions submit(String path, String json) throws Exception {
        return mvc.perform(post(path).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private String request(String email) throws Exception {
        sender.last = null;
        ThreadPoolExecutor pool = (ThreadPoolExecutor) ReflectionTestUtils.getField(resets, "workers");
        long before = pool.getCompletedTaskCount();
        String body = submit(BASE + "request", "{\"email\":\"" + email + "\"}").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        for (int i = 0; i < 300 && pool.getCompletedTaskCount() == before; i++) Thread.sleep(10);
        assertThat(pool.getCompletedTaskCount()).isGreaterThan(before);
        return body;
    }

    private String code() {
        Matcher matcher = Pattern.compile("인증번호: ([0-9]{6})\\n").matcher(sender.last.getText());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private ResultActions confirm(String email, String code, String password) throws Exception {
        return submit(BASE + "confirm", "{\"email\":\"" + email + "\",\"code\":\"" + code
                + "\",\"newPassword\":\"" + password + "\"}");
    }

    @Test
    void identicalResponseAndCooldownForUnknownAndKnownAddresses() throws Exception {
        mvc.perform(get(BASE + "config")).andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true));
        submit(BASE + "request", "{\"email\":\"not-an-email\"}").andExpect(status().isBadRequest());
        String missing = request("missing@example.com");
        assertThat(sender.last).isNull();
        auth.createUser("known@example.com", PASSWORD, "테스트");
        String known = request(" Known@EXAMPLE.COM ");
        assertThat(known).isEqualTo(missing).doesNotContain(code(), "known@example.com");
        assertThat(sender.last.getTo()).containsExactly("known@example.com");
        assertThat(sender.last.getText()).doesNotContain("알림을 꺼");
        for (String local : new String[]{"known", "missing"}) {
            submit(BASE + "request", "{\"email\":\"" + local + "@example.com\"}").andExpect(status().isTooManyRequests());
        }
    }

    @Test
    void pendingDeletionKeepsGenericResponseWithoutSendingOrAcceptingResetCodes() throws Exception {
        String email = "pending-reset@example.test";
        var owner = auth.createUser(email, PASSWORD, "테스트");
        String active = request(email);
        String priorCode = code();
        deletions.requestDeletion(owner.getId());
        confirm(email, priorCode, NEW).andExpect(status().isBadRequest());
        time.advance(60);
        assertThat(request(email)).isEqualTo(active);
        assertThat(sender.last).isNull();
        assertThat(users.findById(owner.getId()).orElseThrow().isDeletionPending()).isTrue();
    }

    @Test
    void onlyASuccessfulResetClearsEarlierWrongLogins() throws Exception {
        String email = "wrong-then-reset@example.com";
        auth.createUser(email, PASSWORD, "테스트");
        for (int attempt = 0; attempt < 5; attempt++) login(email, "wrong-password").andExpect(status().isUnauthorized());
        request(email);
        String code = code();
        confirm(email, "000000".equals(code) ? "111111" : "000000", NEW).andExpect(status().isBadRequest());
        login(email, PASSWORD).andExpect(status().isTooManyRequests());
        confirm(email, code, NEW).andExpect(status().isOk());
        login(email, NEW).andExpect(status().isOk());
    }

    private ResultActions login(String email, String password) throws Exception {
        return submit("/api/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    @Test
    void resetOnlyOnceAndRevokeSessionAndPersistentCookie() throws Exception {
        String email = "session@example.com";
        auth.createUser(email, PASSWORD, "테스트");
        var login = submit("/api/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD
                + "\",\"rememberMe\":true}").andExpect(status().isOk()).andReturn();
        var session = (MockHttpSession) login.getRequest().getSession(false);
        var cookie = login.getResponse().getCookie("PLANNER_REMEMBER");
        request(email);
        String code = code();
        confirm(email, code, "short").andExpect(status().isBadRequest());
        confirm(email, code, NEW).andExpect(status().isOk());
        confirm(email, code, PASSWORD).andExpect(status().isBadRequest());
        assertThat(auth.login(email, PASSWORD)).isNull();
        assertThat(auth.login(email, NEW)).isNotNull();
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").cookie(cookie)).andExpect(status().isUnauthorized());
    }

    @Test
    void exhaustedExpiredAndReplacedCodesFail() throws Exception {
        String email = "attempts@example.com";
        auth.createUser(email, PASSWORD, "테스트");
        request(email);
        String first = code();
        String wrong = first.equals("000000") ? "000001" : "000000";
        for (int i = 0; i < 5; i++) confirm(email, wrong, NEW).andExpect(status().isBadRequest());
        confirm(email, first, NEW).andExpect(status().isBadRequest());
        time.advance(60);
        request(email);
        String replaced = code();
        time.advance(60);
        request(email);
        confirm(email, replaced, NEW).andExpect(status().isBadRequest());
        time.advance(600);
        confirm(email, code(), NEW).andExpect(status().isBadRequest());
        assertThat(auth.login(email, PASSWORD)).isNotNull();
    }

    @Test
    void limitsCodeRequestsPerEmailToFivePerFifteenMinutes() throws Exception {
        String email = "rate@example.com";
        auth.createUser(email, PASSWORD, "테스트");
        for (int i = 0; i < 5; i++) {
            if (i > 0) time.advance(60);
            request(email);
        }
        time.advance(60);
        submit(BASE + "request", "{\"email\":\"" + email + "\"}")
                .andExpect(status().isTooManyRequests());
        time.advance(601);
        request(email);
    }

    @Test
    void concurrentConsumersCannotBothReset() throws Exception {
        String email = "concurrent@example.com";
        auth.createUser(email, PASSWORD, "테스트");
        request(email);
        String code = code();
        var pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var first = pool.submit(() -> { start.await(); return resets.confirm(email, code, NEW); });
            var second = pool.submit(() -> { start.await(); return resets.confirm(email, code, NEW); });
            start.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS)).isNotEqualTo(second.get(5, TimeUnit.SECONDS));
            assertThat(users.findByEmail(email).orElseThrow().getSessionVersion()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void failedDeliveryAndChangedAccountNeverAuthorizeReset() throws Exception {
        String failed = "fail@example.com";
        auth.createUser(failed, PASSWORD, "테스트");
        String normal = request("absent@example.com");
        assertThat(request(failed)).isEqualTo(normal);
        confirm(failed, code(), NEW).andExpect(status().isBadRequest());
        String changed = "changed@example.com";
        var user = auth.createUser(changed, PASSWORD, "테스트");
        request(changed);
        user.invalidateSessions();
        users.saveAndFlush(user);
        confirm(changed, code(), NEW).andExpect(status().isBadRequest());
        assertThat(auth.login(changed, PASSWORD)).isNotNull();
    }
}
