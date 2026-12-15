package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.planner.config.SecurityHeadersFilter;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class LoginLimitApiTests {

    private static final String WRONG = "이메일 또는 비밀번호가 올바르지 않습니다.";

    @Autowired
    private MockMvc mvc;

    private void signUp(String email) throws Exception {
        mvc.perform(post("/api/auth/signup")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"plan-test-77\",\"nickname\":\"제한\"}"))
                .andExpect(status().isCreated());
    }

    private ResultActions login(String email, String password, String ip) throws Exception {
        return mvc.perform(post("/api/auth/login")
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    @Test
    void fiveWrongPasswordsBlockThatEmailEvenWithTheRightPassword() throws Exception {
        signUp("limit-a@example.com");

        for (int i = 0; i < 5; i++) {
            login("limit-a@example.com", "wrong-password", "10.20.0.1")
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value(WRONG));
        }

        String retryAfter = login("LIMIT-A@example.com", "plan-test-77", "10.20.0.2")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value("로그인 시도가 너무 많습니다. 15분 뒤에 다시 시도해 주세요."))
                .andReturn().getResponse().getHeader("Retry-After");
        org.assertj.core.api.Assertions.assertThat(Integer.parseInt(retryAfter)).isBetween(890, 900);

        signUp("limit-b@example.com");
        login("limit-b@example.com", "plan-test-77", "10.20.0.1")
                .andExpect(status().isOk());
    }

    @Test
    void aClassroomsTyposDoNotLockOutTheSharedIp() throws Exception {
        signUp("limit-room@example.com");

        for (int i = 0; i < 30; i++) {
            login("typo" + i + "@limit.example.com", "wrong-password", "10.50.0.1")
                    .andExpect(status().isUnauthorized());
        }
        login("limit-room@example.com", "plan-test-77", "10.50.0.1")
                .andExpect(status().isOk());
    }

    @Test
    void manyAttemptsFromOneIpBlockThatIpOnly() throws Exception {
        signUp("limit-c@example.com");

        for (int i = 0; i < LoginAttemptLimiter.IP_LIMIT; i++) {
            login("nobody" + i + "@limit.example.com", "plan-test-77", "10.30.0.1")
                    .andExpect(status().isUnauthorized());
        }

        login("limit-c@example.com", "plan-test-77", "10.30.0.1")
                .andExpect(status().isTooManyRequests());
        login("limit-c@example.com", "plan-test-77", "10.30.0.2")
                .andExpect(status().isOk());
    }

    @Test
    void inputErrorsAreNotCounted() throws Exception {
        for (int i = 0; i < 25; i++) {
            login("limit-d@example.com", "", "10.40.0.1").andExpect(status().isBadRequest());
            mvc.perform(post("/api/auth/login")
                            .with(request -> {
                                request.setRemoteAddr("10.40.0.1");
                                return request;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"limit-d@example.com\",\"password\":\"x\"}"))
                    .andExpect(status().isForbidden());
        }
        signUp("limit-d@example.com");
        login("limit-d@example.com", "plan-test-77", "10.40.0.1").andExpect(status().isOk());
    }

    @Test
    void securityHeadersAreOnEveryAnswer() throws Exception {
        String csp = SecurityHeadersFilter.CONTENT_SECURITY_POLICY;

        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Content-Security-Policy", csp))
                .andExpect(header().doesNotExist("Strict-Transport-Security"));

        mvc.perform(post("/api/auth/logout"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("X-Frame-Options", "DENY"));

        mvc.perform(get("/api/auth/me").secure(true))
                .andExpect(header().string("Strict-Transport-Security", "max-age=31536000"));
    }

}
