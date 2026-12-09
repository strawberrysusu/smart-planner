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

// 로그인 시도 제한과 보안 머리글이 실제 주소(/api/auth/login 등)에서 약속대로 동작하는지 확인한다.
// 테스트끼리 서버 메모리(시도 기록)를 같이 쓰므로, 이메일과 IP 를 이 파일에서만 쓰는 값으로 정한다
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

    // ip 에서 보낸 것처럼 로그인 요청을 보낸다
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

        // 6번째는 맞는 비밀번호여도, 다른 IP 에서 와도, 대문자로 적어도 429
        String retryAfter = login("LIMIT-A@example.com", "plan-test-77", "10.20.0.2")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value("로그인 시도가 너무 많습니다. 15분 뒤에 다시 시도해 주세요."))
                .andReturn().getResponse().getHeader("Retry-After");
        // 첫 실패부터 15분(900초)이고, 다섯 번 틀리는 데 걸린 시간만큼 줄어든다. 로그인마다 BCrypt 를 돌려서
        // 바쁜 컴퓨터에서는 1초를 넘기므로 900 하나만 기대하지 않는다 (예전에는 899 가 나와서 가끔 실패했다)
        org.assertj.core.api.Assertions.assertThat(Integer.parseInt(retryAfter)).isBetween(890, 900);

        // 같은 IP 에서 다른 회원은 그대로 로그인할 수 있다
        signUp("limit-b@example.com");
        login("limit-b@example.com", "plan-test-77", "10.20.0.1")
                .andExpect(status().isOk());
    }

    // 독립 리뷰 A3·D7: 학원처럼 여럿이 같은 IP 로 나가면 여러 사람의 오타가 한데 쌓인다.
    // 예전에는 20번째 실패부터 그 IP 의 모든 사람이(맞는 비밀번호여도) 15분 동안 막혔다. 지금은 넉넉히 100번이다
    @Test
    void aClassroomsTyposDoNotLockOutTheSharedIp() throws Exception {
        signUp("limit-room@example.com");

        // 같은 IP 에서 30명이 한 번씩 틀림 (오타, 가입 전에 로그인해 봄)
        for (int i = 0; i < 30; i++) {
            login("typo" + i + "@limit.example.com", "wrong-password", "10.50.0.1")
                    .andExpect(status().isUnauthorized());
        }
        // 같은 IP 의 다른 학생은 그대로 로그인된다
        login("limit-room@example.com", "plan-test-77", "10.50.0.1")
                .andExpect(status().isOk());
    }

    @Test
    void manyAttemptsFromOneIpBlockThatIpOnly() throws Exception {
        signUp("limit-c@example.com");

        // 같은 IP 에서 이메일을 바꿔 가며 정한 횟수(100번)만큼 (없는 이메일도 똑같이 센다)
        for (int i = 0; i < LoginAttemptLimiter.IP_LIMIT; i++) {
            login("nobody" + i + "@limit.example.com", "plan-test-77", "10.30.0.1")
                    .andExpect(status().isUnauthorized());
        }

        // 그 IP 에서는 진짜 회원도 막힌다
        login("limit-c@example.com", "plan-test-77", "10.30.0.1")
                .andExpect(status().isTooManyRequests());
        // 다른 IP 에서는 된다
        login("limit-c@example.com", "plan-test-77", "10.30.0.2")
                .andExpect(status().isOk());
    }

    @Test
    void inputErrorsAreNotCounted() throws Exception {
        // 빈 값(400)과 헤더 없는 요청(403)은 비밀번호를 비교하지 않으므로 세지 않는다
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

        // 로그인 안 한 사람의 401 (문지기가 돌려보낸 답)
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Content-Security-Policy", csp))
                // http 로 온 요청에는 HSTS 를 붙이지 않는다
                .andExpect(header().doesNotExist("Strict-Transport-Security"));

        // 헤더 없는 POST 의 403 에도 붙는다
        mvc.perform(post("/api/auth/logout"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("X-Frame-Options", "DENY"));

        // https 로 온 요청에는 HSTS 가 붙는다
        mvc.perform(get("/api/auth/me").secure(true))
                .andExpect(header().string("Strict-Transport-Security", "max-age=31536000"));
    }

}
