package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class AuthApiTests {

    private static final String HEADER = "X-Requested-With";

    @Autowired
    private MockMvc mvc;

    @Test
    void anonymousIsBlockedFromProtectedApi() throws Exception {
        mvc.perform(get("/api/hello"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("로그인이 필요합니다."));

        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/no-such-api"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousRequestDoesNotCreateSession() throws Exception {
        MvcResult result = mvc.perform(get("/api/hello")).andReturn();

        assertThat(result.getRequest().getSession(false)).isNull();
    }

    @Test
    void writeRequestWithoutHeaderIsRejected() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@example.com\",\"password\":\"plan-test-77\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("잘못된 요청입니다."));

        mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@example.com\",\"password\":\"plan-test-77\",\"nickname\":\"a\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void signupRejectsBadInputWithKoreanMessage() throws Exception {
        mvc.perform(post("/api/auth/signup")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"short@example.com\",\"password\":\"1234567\",\"nickname\":\"짧음\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("비밀번호는 8자 이상이어야 합니다."));

        mvc.perform(post("/api/auth/signup")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("입력값을 확인해 주세요."));
    }

    @Test
    void signupLoginMeLogoutFlow() throws Exception {
        String signupCode = TestAccounts.requestSignUp(mvc, "Flow@Example.com", "plan-test-77", "흐름");
        mvc.perform(post("/api/auth/login")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"flow@example.com\",\"password\":\"plan-test-77\"}"))
                .andExpect(status().isUnauthorized());
        MvcResult signup = mvc.perform(post("/api/auth/signup/verify")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"flow@example.com\",\"code\":\"" + signupCode + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("flow@example.com"))
                .andExpect(jsonPath("$.nickname").value("흐름"))
                .andReturn();
        String signupBody = signup.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(signupBody).doesNotContain("password").doesNotContain("Hash").doesNotContain("$2");
        assertThat(signup.getRequest().getSession(false)).isNull();

        mvc.perform(post("/api/auth/signup")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"FLOW@example.com\",\"password\":\"plan-test-88\",\"nickname\":\"또\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 가입된 이메일입니다."));

        String wrong = "이메일 또는 비밀번호가 올바르지 않습니다.";
        mvc.perform(post("/api/auth/login")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"flow@example.com\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(wrong));
        mvc.perform(post("/api/auth/login")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\",\"password\":\"plan-test-77\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(wrong));

        mvc.perform(post("/api/auth/login")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest());

        MockHttpSession oldSession = new MockHttpSession();
        MvcResult login = mvc.perform(post("/api/auth/login")
                        .session(oldSession)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"flow@example.com\",\"password\":\"plan-test-77\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("흐름"))
                .andReturn();
        String loginBody = login.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(loginBody).doesNotContain("password").doesNotContain("Hash").doesNotContain("$2");
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(session).isNotNull();
        assertThat(oldSession.isInvalid()).isTrue();
        assertThat(session.getId()).isNotEqualTo(oldSession.getId());

        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("flow@example.com"));
        mvc.perform(get("/api/hello").session(session))
                .andExpect(status().isOk());

        mvc.perform(post("/api/auth/logout").session(session))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk());

        mvc.perform(post("/api/auth/logout").session(session).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isUnauthorized());
    }

}
