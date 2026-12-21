package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.InstantSource;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.planner.user.UserRepository;

// 테스트 기본 설정은 SMTP 없이 로컬 발송함만 켠 상태다
@SpringBootTest
@AutoConfigureMockMvc(printOnlyOnFailure = false, print = org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint.NONE)
@AutoConfigureTestDatabase
class SignupVerificationApiTests {
    private static final String REQUESTED = "인증번호를 보내드렸어요. 10분 안에 입력해 주세요.";
    private static final String INVALID_CODE = "인증번호가 올바르지 않거나 만료되었습니다. 5회 실패하면 다시 요청해 주세요.";
    private static final String TOO_MANY = "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.";

    @TestConfiguration(proxyBeanMethods = false)
    static class Fixture {
        volatile Instant now = Instant.parse("2030-01-01T00:00:00Z");

        @Bean
        @Primary
        Clock signupTestClock() {
            return ((InstantSource) () -> now).withZone(ZoneOffset.UTC);
        }

        void advance(long seconds) {
            now = now.plusSeconds(seconds);
        }
    }

    @Autowired MockMvc mvc;
    @Autowired Fixture time;
    @Autowired AuthService auth;
    @Autowired UserRepository users;

    private ResultActions submit(String path, String json) throws Exception {
        return mvc.perform(post(path).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private String outboxBody() throws Exception {
        return mvc.perform(get("/api/auth/mail-outbox"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> messages(String body) {
        return JsonPath.read(body, "$.messages");
    }

    private int outboxCount() throws Exception {
        return messages(outboxBody()).size();
    }

    @Test
    void localOutboxRejectsRemoteAndForwardedRequests() throws Exception {
        mvc.perform(get("/api/auth/mail-outbox").with(request -> {
            request.setRemoteAddr("192.0.2.1");
            return request;
        })).andExpect(status().isNotFound());
        mvc.perform(get("/api/auth/mail-outbox").header("X-Forwarded-For", "192.0.2.1"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/auth/mail-outbox").header("Forwarded", "for=192.0.2.1"))
                .andExpect(status().isNotFound());
    }

    private Map<String, Object> waitForCode(int before, String email) throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            List<Map<String, Object>> messages = messages(outboxBody());
            if (messages.size() > before) {
                Map<String, Object> last = messages.get(messages.size() - 1);
                if ("signup".equals(last.get("kind")) && email.equals(last.get("to"))) {
                    assertThat(String.valueOf(last.get("code"))).matches("[0-9]{6}");
                    return last;
                }
            }
            Thread.sleep(10);
        }
        throw new AssertionError("가입 인증번호가 로컬 발송함에 나타나지 않았습니다: " + email);
    }

    private String signup(String email, String nickname) throws Exception {
        int before = outboxCount();
        submit("/api/auth/signup", "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD
                + "\",\"nickname\":\"" + nickname + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(REQUESTED));
        return String.valueOf(waitForCode(before, email).get("code"));
    }

    private ResultActions verify(String email, String code) throws Exception {
        return submit("/api/auth/signup/verify", "{\"email\":\"" + email + "\",\"code\":\"" + code + "\"}");
    }

    private ResultActions login(String email) throws Exception {
        return submit("/api/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}");
    }

    @Test
    void requestSendsHtmlCodeAndOnlyVerificationCreatesAccount() throws Exception {
        String email = "signup-otp-new@example.com";
        int before = outboxCount();
        MvcResult requested = submit("/api/auth/signup",
                "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"nickname\":\"새회원\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(REQUESTED))
                .andReturn();
        String requestBody = requested.getResponse().getContentAsString(StandardCharsets.UTF_8);
        Map<String, Object> mail = waitForCode(before, email);
        String code = String.valueOf(mail.get("code"));
        assertThat(requestBody).doesNotContain(code);
        assertThat(users.findByEmail(email)).isEmpty();

        String subject = String.valueOf(mail.get("subject"));
        String text = String.valueOf(mail.get("text"));
        String html = String.valueOf(mail.get("html"));
        assertThat(subject).contains("회원가입 인증번호");
        assertThat(text).contains("인증번호: " + code).contains("회원가입").contains("10분");
        assertThat(html).contains("<!DOCTYPE html>", "<html lang=\"ko\">", "background:#F4F7F6",
                "border-radius:24px", "font-size:36px", "letter-spacing:10px", code, "회원가입", "10분", "최대 5회",
                "src=\"cid:pentask-icon\"", "alt=\"pentask\"")
                .doesNotContain("<script", "http://", "https://", ">p</td>");

        login(email).andExpect(status().isUnauthorized());
        String wrong = code.equals("000000") ? "000001" : "000000";
        verify(email, wrong).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_CODE));
        assertThat(users.findByEmail(email)).isEmpty();

        MvcResult created = verify(email, code).andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.nickname").value("새회원"))
                .andReturn();
        assertThat(created.getRequest().getSession(false)).isNull();
        String createdBody = created.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(createdBody).doesNotContain("password").doesNotContain("Hash").doesNotContain("$2");
        assertThat(users.findByEmail(email)).isPresent();

        verify(email, code).andExpect(status().isBadRequest());
        login(email).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));

        int after = outboxCount();
        submit("/api/auth/signup", "{\"email\":\"" + email.toUpperCase() + "\",\"password\":\"" + PASSWORD
                + "\",\"nickname\":\"중복\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 가입된 이메일입니다."));
        assertThat(outboxCount()).isEqualTo(after);
    }

    @Test
    void cooldownExpiryAttemptLimitAndReplacedCodes() throws Exception {
        String replaced = "signup-otp-replaced@example.com";
        String oldCode = signup(replaced, "재전송");
        submit("/api/auth/signup", "{\"email\":\"" + replaced + "\",\"password\":\"" + PASSWORD
                + "\",\"nickname\":\"재전송\"}")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value(TOO_MANY));
        time.advance(60);
        String newCode = signup(replaced, "재전송");
        assertThat(newCode).isNotEqualTo(oldCode);
        verify(replaced, oldCode).andExpect(status().isBadRequest());
        verify(replaced, newCode).andExpect(status().isCreated());

        String exhausted = "signup-otp-exhausted@example.com";
        String exhaustedCode = signup(exhausted, "소진");
        String wrong = exhaustedCode.equals("000000") ? "000001" : "000000";
        for (int i = 0; i < 5; i++) {
            verify(exhausted, wrong).andExpect(status().isBadRequest());
        }
        verify(exhausted, exhaustedCode).andExpect(status().isBadRequest());
        assertThat(users.findByEmail(exhausted)).isEmpty();

        String expired = "signup-otp-expired@example.com";
        String expiredCode = signup(expired, "만료");
        time.advance(601);
        verify(expired, expiredCode).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_CODE));
        assertThat(users.findByEmail(expired)).isEmpty();
    }

    @Test
    void limitsCodeRequestsPerEmailToFivePerFifteenMinutes() throws Exception {
        String email = "signup-otp-rate@example.com";
        for (int i = 0; i < 5; i++) {
            if (i > 0) time.advance(60);
            signup(email, "제한");
        }
        time.advance(60);
        submit("/api/auth/signup", "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD
                + "\",\"nickname\":\"제한\"}")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value(TOO_MANY));
        time.advance(601);
        signup(email, "제한");
    }

    @Test
    void passwordLoginRequiresVerifiedEmailButAllowsLegacyRows() throws Exception {
        var unverified = auth.createUser("signup-unverified@example.com", PASSWORD, "미확인");
        ReflectionTestUtils.setField(unverified, "emailVerified", false);
        users.saveAndFlush(unverified);
        login("signup-unverified@example.com").andExpect(status().isUnauthorized());

        var legacy = auth.createUser("signup-legacy@example.com", PASSWORD, "예전");
        ReflectionTestUtils.setField(legacy, "emailVerified", null);
        users.saveAndFlush(legacy);
        login("signup-legacy@example.com").andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("signup-legacy@example.com"));
    }
}
