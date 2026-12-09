package com.planner.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

// 테스트에서 "가입하고 로그인한 사람" 을 빠르게 만드는 도우미
public final class TestAccounts {

    public static final String HEADER = "X-Requested-With";

    // 테스트 계정의 비밀번호. 너무 쉬운 비밀번호(password1, 12345678 등)는 가입에서 막히므로 규칙을 통과하는 값을 쓴다
    public static final String PASSWORD = "plan-test-77";

    private TestAccounts() {
    }

    // 가입하고 로그인한 뒤, 로그인된 세션을 돌려준다
    public static MockHttpSession signUpAndLogin(MockMvc mvc, String email, String nickname) throws Exception {
        mvc.perform(post("/api/auth/signup")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"nickname\":\"" + nickname + "\"}"))
                .andExpect(status().isCreated());

        MvcResult login = mvc.perform(post("/api/auth/login")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    // 설문까지 마친 세션
    public static MockHttpSession surveyed(MockMvc mvc, String email, String nickname, String situation,
            String useType) throws Exception {
        MockHttpSession session = signUpAndLogin(mvc, email, nickname);
        mvc.perform(post("/api/survey")
                        .session(session)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"situation\":\"" + situation + "\",\"useType\":\"" + useType + "\"}"))
                .andExpect(status().isOk());
        return session;
    }

}
