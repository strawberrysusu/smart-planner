package com.planner.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;
import com.planner.auth.LoginSession;
import tools.jackson.databind.json.JsonMapper;

public final class TestAccounts {

    public static final String HEADER = "X-Requested-With";

    public static final String PASSWORD = "plan-test-77";

    private TestAccounts() {
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    public static HttpHeaders settingsHeaders(MockMvc mvc, MockHttpSession session) throws Exception {
        return settingsHeaders(mvc, session, Map.of("password", PASSWORD));
    }

    public static HttpHeaders settingsHeaders(MockMvc mvc, MockHttpSession session, Map<String, String> credentials)
            throws Exception {
        String user = session.getAttribute(LoginSession.USER_ID).toString();
        var response = mvc.perform(post("/api/reauth").session(session).header(HEADER, "fetch")
                        .header("X-Planner-User", user).contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsBytes(credentials)))
                .andExpect(status().isOk()).andReturn().getResponse();
        String token = JsonPath.read(response.getContentAsString(), "$.token");
        var headers = new HttpHeaders();
        headers.set("X-Planner-User", user);
        headers.set("X-Settings-Proof", token);
        return headers;
    }

    private static void verifySignup(MockMvc mvc, String email, String code) throws Exception {
        mvc.perform(post("/api/auth/signup/verify")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isCreated());
    }

    public static String requestSignUp(MockMvc mvc, String email, String password, String nickname) throws Exception {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        mvc.perform(post("/api/auth/signup")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"nickname\":\"" + nickname + "\"}"))
                .andExpect(status().isOk());
        for (int i = 0; i < 1000; i++) {
            String body = mvc.perform(get("/api/auth/mail-outbox"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            String code = null;
            List<Map<String, Object>> messages = JsonPath.read(body, "$.messages");
            for (Map<String, Object> message : messages) {
                if ("signup".equals(message.get("kind")) && normalized.equals(message.get("to"))) {
                    code = String.valueOf(message.get("code"));
                }
            }
            if (code != null) return code;
            Thread.sleep(10);
        }
        throw new AssertionError("가입 인증번호가 로컬 발송함에 나타나지 않았습니다: " + email);
    }

    public static void signUp(MockMvc mvc, String email, String nickname) throws Exception {
        verifySignup(mvc, email, requestSignUp(mvc, email, PASSWORD, nickname));
    }

    public static MockHttpSession signUpAndLogin(MockMvc mvc, String email, String nickname) throws Exception {
        signUp(mvc, email, nickname);
        return login(mvc, email);
    }

    public static MockHttpSession login(MockMvc mvc, String email) throws Exception {
        MvcResult login = mvc.perform(post("/api/auth/login")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) login.getRequest().getSession(false);
    }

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
