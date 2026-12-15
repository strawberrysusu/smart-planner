package com.planner.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
