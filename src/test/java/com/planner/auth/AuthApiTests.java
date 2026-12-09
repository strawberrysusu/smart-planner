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

// 서버를 실제로 띄우지 않고 가짜 요청을 보내서, 주소·상태 코드·문지기가 약속대로 움직이는지 확인한다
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
        // 가입: 201, 응답에 비밀번호와 관련된 글자가 없어야 한다
        MvcResult signup = mvc.perform(post("/api/auth/signup")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"Flow@Example.com\",\"password\":\"plan-test-77\",\"nickname\":\"흐름\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("flow@example.com"))
                .andExpect(jsonPath("$.nickname").value("흐름"))
                .andReturn();
        String signupBody = signup.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(signupBody).doesNotContain("password").doesNotContain("Hash").doesNotContain("$2");
        // 가입만으로는 로그인되지 않는다
        assertThat(signup.getRequest().getSession(false)).isNull();

        // 같은 이메일(대소문자만 다름)로 다시 가입: 409
        mvc.perform(post("/api/auth/signup")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"FLOW@example.com\",\"password\":\"plan-test-88\",\"nickname\":\"또\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 가입된 이메일입니다."));

        // 틀린 비밀번호와 없는 이메일은 같은 답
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

        // 빈 값: 400
        mvc.perform(post("/api/auth/login")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest());

        // 로그인: 200, 세션이 생긴다. 미리 들고 있던 세션은 버려지고 새 세션으로 바뀐다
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

        // 로그인한 세션으로는 내 정보와 보호된 API 를 쓸 수 있다
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("flow@example.com"));
        mvc.perform(get("/api/hello").session(session))
                .andExpect(status().isOk());

        // 헤더 없는 로그아웃은 403 이고 로그인은 그대로다
        mvc.perform(post("/api/auth/logout").session(session))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk());

        // 로그아웃: 204, 그 뒤에는 같은 세션으로 401
        mvc.perform(post("/api/auth/logout").session(session).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isUnauthorized());
    }

}
