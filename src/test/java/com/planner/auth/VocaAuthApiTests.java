package com.planner.auth;

import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.config.AccountMatchInterceptor;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

@SpringBootTest(properties = "VOCA_SSO_SECRET=" + VocaAuthApiTests.CLIENT)
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class VocaAuthApiTests {
    static final String CLIENT = "test-only-voca-0123456789abcdef0";
    private static final String AUTH = "/api/auth/voca/authorize";
    private static final String EXCHANGE = "/api/auth/voca/exchange";
    private static final String SCREEN = AccountMatchInterceptor.HEADER;
    private static final String CLIENT_HEADER = "X-Voca-Client";
    private static final String VERIFIER = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";
    private static final String CHALLENGE = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    private MockHttpSession account(String tag) throws Exception {
        return TestAccounts.signUpAndLogin(mvc, "voca-" + tag + "@example.com", "단어공부");
    }

    private Long id(MockHttpSession session) {
        return (Long) session.getAttribute(LoginSession.USER_ID);
    }

    private MockHttpServletRequestBuilder authorize() {
        return post(AUTH).contentType(MediaType.APPLICATION_JSON).content("{\"challenge\":\"" + CHALLENGE + "\"}");
    }

    private String issue(MockHttpSession session) throws Exception {
        String body = mvc.perform(authorize().session(session).header(SCREEN, id(session)).header(HEADER, "fetch"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString();
        Map<String, String> response = JsonPath.read(body, "$");
        assertThat(response).containsOnlyKeys("code");
        String code = response.get("code");
        assertThat(code).matches("[A-Za-z0-9_-]{43}");
        assertThat(Base64.getUrlDecoder().decode(code)).hasSize(32);
        return code;
    }

    private MockHttpServletRequestBuilder exchange(String code, String verifier) {
        return post(EXCHANGE).contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + code + "\",\"verifier\":\"" + verifier + "\"}");
    }

    private MockHttpServletRequestBuilder redeem(String code) {
        return exchange(code, VERIFIER).header(HEADER, "fetch").header(CLIENT_HEADER, CLIENT);
    }

    private String subject(String code) throws Exception {
        var result = mvc.perform(redeem(code)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store")).andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
        Map<String, String> response = JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$");
        assertThat(response).containsOnlyKeys("subject", "nickname").containsEntry("nickname", "단어공부");
        assertThat(response.get("subject")).matches("[A-Za-z0-9_-]{43}");
        return response.get("subject");
    }

    @Test
    void missingOrShortSecretDisablesBothRoutes() {
        for (String value : List.of("", " ", "short")) {
            var disabled = new VocaAuthController(null, value);
            assertThatThrownBy(() -> disabled.authorize(new VocaAuthController.Authorization(null), null))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
            assertThatThrownBy(() -> disabled.exchange(new VocaAuthController.Exchange(null, null), null))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        }
    }

    @Test
    void issueRequiresLoginCsrfAndMatchingScreen() throws Exception {
        var session = account("guard");
        mvc.perform(authorize().header(HEADER, "fetch").header(SCREEN, id(session))).andExpect(status().isUnauthorized());
        mvc.perform(authorize().session(session).header(SCREEN, id(session))).andExpect(status().isForbidden());
        mvc.perform(authorize().session(session).header(HEADER, "fetch")).andExpect(status().isConflict());
        mvc.perform(authorize().session(session).header(HEADER, "fetch").header(SCREEN, id(session) + 1))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        for (String value : List.of("null", "{}", "1".repeat(43), "\"short\"", "\"" + CHALLENGE + "=\"",
                "\"" + "+".repeat(43) + "\"", "\"" + "B".repeat(43) + "\"")) {
            mvc.perform(authorize().session(session).header(HEADER, "fetch").header(SCREEN, id(session))
                    .content("{\"challenge\":" + value + "}")).andExpect(status().isBadRequest());
        }
    }

    @Test
    void onlyAuthenticatedServerCanConsumeCodeAndSessionAloneIsInsufficient() throws Exception {
        var session = account("client");
        String code = issue(session);
        mvc.perform(exchange(code, VERIFIER).header(CLIENT_HEADER, CLIENT)).andExpect(status().isForbidden());
        mvc.perform(exchange(code, VERIFIER).header(HEADER, "fetch").session(session)).andExpect(status().isUnauthorized());
        mvc.perform(exchange(code, VERIFIER).header(HEADER, "fetch").header(CLIENT_HEADER, CLIENT + "x"))
                .andExpect(status().isUnauthorized());
        mvc.perform(redeem(code).header(CLIENT_HEADER, CLIENT)).andExpect(status().isUnauthorized());
        String subject = subject(code);
        mvc.perform(redeem(code)).andExpect(status().isBadRequest());
        String key = jdbc.queryForObject("select local_key from users where id = ?", String.class, id(session));
        assertThat(Base64.getUrlDecoder().decode(subject)).isNotEqualTo(Base64.getDecoder().decode(key));
        assertThat(subject(issue(account("different")))).isNotEqualTo(subject);
    }

    @Test
    void invalidVerifierConsumesCodeAndErrorsDoNotEchoSecrets() throws Exception {
        var session = account("proof");
        for (String verifier : List.of(VERIFIER + "x", "z".repeat(42), "z".repeat(129), "?".repeat(43))) {
            String code = issue(session);
            String error = mvc.perform(exchange(code, verifier).header(HEADER, "fetch").header(CLIENT_HEADER, CLIENT))
                    .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
            assertThat(error).doesNotContain(code, verifier, CLIENT, CHALLENGE);
            mvc.perform(redeem(code)).andExpect(status().isBadRequest());
        }
        String error = mvc.perform(redeem("invalid").content("{\"code\":" + VERIFIER))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertThat(error).doesNotContain(VERIFIER, CLIENT);
    }

    @Test
    void concurrentExchangesHaveOneWinner() throws Exception {
        String code = issue(account("race"));
        assertThat(Together.run(List.of(
                () -> mvc.perform(redeem(code)).andReturn().getResponse().getStatus(),
                () -> mvc.perform(redeem(code)).andReturn().getResponse().getStatus())))
                .containsExactlyInAnyOrder(200, 400);
    }

    @Test
    void logoutInvalidatesPendingCodeButSubjectSurvivesNewLogin() throws Exception {
        var session = account("logout");
        String first = subject(issue(session));
        String pending = issue(session);
        mvc.perform(post("/api/auth/logout").session(session).header(HEADER, "fetch")).andExpect(status().isNoContent());
        mvc.perform(redeem(pending)).andExpect(status().isBadRequest());
        var login = mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"voca-logout@example.com\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk()).andReturn();
        assertThat(subject(issue((MockHttpSession) login.getRequest().getSession(false)))).isEqualTo(first);
    }

    @Test
    void passwordChangeInvalidatesPendingCodeEvenWhenSessionRemainsActive() throws Exception {
        var session = account("password");
        String first = subject(issue(session));
        String pending = issue(session);
        mvc.perform(put("/api/settings/password").session(session).headers(settingsHeaders(mvc, session)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"new-password-1\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(redeem(pending)).andExpect(status().isBadRequest());
        assertThat(subject(issue(session))).isEqualTo(first);
    }

    @Test
    void replacementWithSameIdAndEmailCannotInheritOldCodeOrSubject() throws Exception {
        var session = account("replacement");
        String original = subject(issue(session));
        String pending = issue(session);
        jdbc.update("update users set local_key = null where id = ?", id(session));
        mvc.perform(redeem(pending)).andExpect(status().isBadRequest());
        assertThat(subject(issue(session))).isNotEqualTo(original);
    }
}
