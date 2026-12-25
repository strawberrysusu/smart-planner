package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.InstantSource;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.config.TimeConfig;
import com.planner.support.TestAccounts;
import com.planner.user.UserRepository;

@SpringBootTest(properties = "planner.mail.enabled=false")
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class SettingsReauthTests {
    private static final String USER = "X-Planner-User";
    private static final String PROOF = "X-Settings-Proof";
    private static final String REAUTH = "/api/reauth";
    private static final String SETTINGS = "/api/settings";
    private static final String LABELS = "/api/labels";
    private static final String LABEL = "{\"name\":\"Gym\",\"color\":\"green\"}";
    private static final int TTL_MS = 600_000;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestTime {
        volatile Instant now = Instant.parse("2030-01-01T00:00:00Z");

        @Bean @Primary
        Clock reauthClock() {
            return ((InstantSource) () -> now).withZone(TimeConfig.ZONE);
        }
    }

    @Autowired MockMvc mvc;
    @Autowired TestTime time;
    @Autowired UserRepository users;

    private MockHttpSession account(String email) throws Exception {
        return TestAccounts.surveyed(mvc, email, "재인증", "STUDENT", "SOLO");
    }

    private MockHttpSession login(String email) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    private ResultActions send(MockHttpSession session, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.session(session).header(USER, session.getAttribute(LoginSession.USER_ID))
                .header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON));
    }

    private ResultActions password(MockHttpSession session, String password) throws Exception {
        return send(session, post(REAUTH).content("{\"password\":\"" + password + "\"}"));
    }

    private String proof(MockHttpSession session, String password) throws Exception {
        String body = password(session, password).andExpect(status().isOk())
                .andExpect(jsonPath("$.ttlMs").value(TTL_MS))
                .andExpect(jsonPath("$.token").isString()).andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(body, "$.token");
        assertThat(token).isNotBlank();
        return token;
    }

    private void required(MockHttpSession session, MockHttpServletRequestBuilder request) throws Exception {
        send(session, request).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REAUTH_REQUIRED"));
    }

    @Test
    void protectedRoutesRequireProofBeforeReadingOrChangingData() throws Exception {
        var session = account("reauth-routes@example.com");
        required(session, get(SETTINGS));
        for (String field : List.of("nickname", "password", "situation", "email-notify")) {
            required(session, put(SETTINGS + "/" + field).content("{}"));
        }
        for (String action : List.of("link", "link/confirm", "pair", "unpair")) {
            required(session, post("/api/auth/google/" + action).content("{}"));
        }
    }

    @Test
    void labelManagementDoesNotRequireSettingsProof() throws Exception {
        var session = account("reauth-labels@example.com");
        send(session, get(LABELS)).andExpect(status().isOk())
                .andExpect(jsonPath("$.limit").value(20))
                .andExpect(jsonPath("$.nameMax").value(10));
        send(session, post(LABELS).content(LABEL)).andExpect(status().isCreated());
        send(session, put(LABELS + "/-1/spoon").content("{\"reward\":4}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.other.spoonReward").value(4));
        send(session, delete(LABELS + "/999999").param("dayCount", "0")).andExpect(status().isNotFound());
    }

    @Test
    void onlyRequestsCarryingTheIssuedProofCanReadAndWriteSettingsAndLabels() throws Exception {
        var session = account("reauth-access@example.com");
        required(session, get(SETTINGS));
        String token = proof(session, PASSWORD);
        required(session, get(SETTINGS));
        required(session, get(SETTINGS).header(PROOF, token + "x"));
        send(session, put(SETTINGS + "/nickname").header(PROOF, token).content("{\"nickname\":\"새이름\"}"))
                .andExpect(status().isOk());
        send(session, post(LABELS).header(PROOF, token).content(LABEL)).andExpect(status().isCreated());
        send(session, get(SETTINGS).header(PROOF, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.user.nickname").value("새이름"))
                .andExpect(jsonPath("$.labels[?(@.name == 'Gym')]").isNotEmpty());
    }

    @Test
    void proofCannotBeSharedWithAnotherSessionOrAccount() throws Exception {
        String email = "reauth-owner@example.com";
        var owner = account(email);
        String token = proof(owner, PASSWORD);
        var second = login(email);
        var other = account("reauth-other@example.com");
        required(second, get(SETTINGS).header(PROOF, token));
        required(other, get(SETTINGS).header(PROOF, token));
        send(owner, get(SETTINGS).header(PROOF, token)).andExpect(status().isOk());
    }

    @Test
    void logoutInvalidatesTheSessionAndLoggingBackInDoesNotRestoreProof() throws Exception {
        String email = "reauth-logout@example.com";
        var session = account(email);
        String token = proof(session, PASSWORD);
        send(session, post("/api/auth/logout")).andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
        mvc.perform(get(SETTINGS).header(PROOF, token)).andExpect(status().isUnauthorized());
        required(login(email), get(SETTINGS).header(PROOF, token));
    }

    @Test
    void logoutAllRequiresTheCurrentAccountAndFreshSettingsProof() throws Exception {
        String path = "/api/settings/logout-all";
        String email = "logout-all-guard@example.com";
        var session = account(email);
        var other = login(email);
        String token = proof(session, PASSWORD);
        mvc.perform(post(path).header(HEADER, "fetch")).andExpect(status().isUnauthorized());
        mvc.perform(post(path).session(session).header(USER, session.getAttribute(LoginSession.USER_ID))
                        .header(PROOF, token)).andExpect(status().isForbidden());
        mvc.perform(post(path).session(session).header(HEADER, "fetch").header(PROOF, token))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(post(path).session(session).header(HEADER, "fetch").header(USER, "-1").header(PROOF, token))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        required(session, post(path));
        required(other, post(path).header(PROOF, token));
        time.now = time.now.plusMillis(TTL_MS);
        required(session, post(path).header(PROOF, token));
        send(other, get("/api/auth/me")).andExpect(status().isOk());
        send(session, post(path).header(PROOF, proof(session, PASSWORD))).andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
        send(other, get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void changingPasswordRequiresFreshProofEvenInTheSurvivingSession() throws Exception {
        var session = account("reauth-change@example.com");
        String old = proof(session, PASSWORD);
        String next = "new-plan-test-519";
        send(session, put(SETTINGS + "/password").header(PROOF, old)
                .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"" + next + "\"}"))
                .andExpect(status().isNoContent());
        required(session, get(SETTINGS).header(PROOF, old));
        password(session, PASSWORD).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REAUTH_PASSWORD"));
        String fresh = proof(session, next);
        send(session, get(SETTINGS).header(PROOF, fresh)).andExpect(status().isOk());
    }

    @Test
    void fifthWrongPasswordAndSubsequentCorrectPasswordAreRateLimited() throws Exception {
        var session = account("reauth-limit@example.com");
        for (int attempt = 1; attempt < 5; attempt++) {
            password(session, "wrong-password").andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("REAUTH_PASSWORD"))
                    .andExpect(jsonPath("$.token").doesNotExist());
        }
        for (String value : List.of("wrong-password", PASSWORD)) {
            password(session, value).andExpect(status().isTooManyRequests())
                    .andExpect(jsonPath("$.code").value("REAUTH_LIMIT"))
                    .andExpect(jsonPath("$.token").doesNotExist());
        }
        var another = login("reauth-limit@example.com");
        password(another, PASSWORD).andExpect(status().isTooManyRequests());
        password(account("reauth-unaffected@example.com"), PASSWORD).andExpect(status().isOk());
        time.now = time.now.plusMillis(TTL_MS);
        password(another, PASSWORD).andExpect(status().isOk());
    }

    @Test
    void wrongPasswordsBeforeAPasswordResetAreNotCountedAfterwards() throws Exception {
        String email = "reauth-reset@example.com";
        var session = account(email);
        for (int attempt = 0; attempt < 5; attempt++) password(session, "wrong-password");
        password(login(email), PASSWORD).andExpect(status().isTooManyRequests());
        var user = users.findByEmail(email).orElseThrow();
        user.changePasswordHash(user.getPasswordHash()); // 재설정처럼 세션 버전만 올린다
        users.save(user);
        password(login(email), PASSWORD).andExpect(status().isOk());
    }

    @Test
    void proofExpiresExactlyTenMinutesAfterIssueEvenWhenUsedJustBeforeExpiry() throws Exception {
        var session = account("reauth-expire@example.com");
        String token = proof(session, PASSWORD);
        time.now = time.now.plusMillis(TTL_MS - 1);
        send(session, get(SETTINGS).header(PROOF, token)).andExpect(status().isOk());
        time.now = time.now.plusMillis(1);
        required(session, get(SETTINGS).header(PROOF, token));
    }

    @Test
    void accountWithoutGoogleCannotRequestMailOrUseAnUnissuedCode() throws Exception {
        var session = account("reauth-mail@example.com");
        send(session, get(REAUTH)).andExpect(status().isOk())
                .andExpect(jsonPath("$.emailAllowed").value(false))
                .andExpect(jsonPath("$.mailAvailable").value(false));
        send(session, post(REAUTH + "/email").content("{}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("REAUTH_MAIL"));
        send(session, post(REAUTH).content("{\"code\":\"123456\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("REAUTH_CODE"))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void reauthPostsRequireBothAccountAndCsrfHeaders() throws Exception {
        var session = account("reauth-headers@example.com");
        for (String path : List.of(REAUTH, REAUTH + "/email")) {
            String body = path.equals(REAUTH) ? "{\"password\":\"" + PASSWORD + "\"}" : "{}";
            mvc.perform(post(path).session(session).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
            mvc.perform(post(path).session(session).header(USER, session.getAttribute(LoginSession.USER_ID))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
    }

    @Test void deviceLogoutPreferenceRequiresProofAndRevokesRememberedLogin() throws Exception {
        var session = account("device-toggle@example.com");
        String endpoint = "/api/settings/auto-logout";
        String read = "/api/auth/auto-logout";
        send(session, get(read)).andExpect(jsonPath("$.enabled").value(true));
        send(session, post(endpoint).content("{\"enabled\":false}")).andExpect(status().isForbidden());
        var headers = TestAccounts.settingsHeaders(mvc, session);
        var response = mvc.perform(post(endpoint).session(session).headers(headers).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false)).andReturn().getResponse();
        var cookie = response.getCookie("PLANNER_REMEMBER");
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();
        send(session, get(read).cookie(cookie)).andExpect(jsonPath("$.enabled").value(false));
        mvc.perform(post(endpoint).cookie(cookie).session(session).headers(headers).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true));
        mvc.perform(get("/api/auth/me").cookie(cookie)).andExpect(status().isUnauthorized());
        send(session, get(read)).andExpect(jsonPath("$.enabled").value(true));
    }
}
