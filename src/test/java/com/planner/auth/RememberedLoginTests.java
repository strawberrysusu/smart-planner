package com.planner.auth;

import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.HexFormat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.config.LoginCheckInterceptor;
import com.planner.config.TimeConfig;

import jakarta.servlet.http.Cookie;

@SpringBootTest(properties = "server.servlet.session.cookie.secure=true")
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class RememberedLoginTests {

    private static final String REMEMBER = "PLANNER_REMEMBER";
    private static final String ME = "/api/auth/me";
    private static final Duration COOKIE_LIFETIME = Duration.ofDays(400);

    @TestConfiguration(proxyBeanMethods = false)
    static class TimeFixture {
        private Instant now = Instant.parse("2030-01-01T00:00:00Z");

        @Bean @Primary
        Clock testClock() {
            return ((InstantSource) () -> now).withZone(TimeConfig.ZONE);
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }
    }

    @Autowired private MockMvc mvc;
    @Autowired private TimeFixture time;
    @Autowired private JdbcTemplate jdbc;

    private String signUp(String name) throws Exception {
        String email = "remember-" + name + "@example.com";
        com.planner.support.TestAccounts.signUp(mvc, email, "로그인");
        return email;
    }

    private MvcResult login(String email, Boolean remember, Cookie... existing) throws Exception {
        String choice = remember == null ? "" : ",\"rememberMe\":" + remember;
        MockHttpServletRequestBuilder request = post("/api/auth/login").secure(true).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"" + choice + "}");
        if (existing.length > 0) {
            request.cookie(existing);
        }
        return mvc.perform(request).andExpect(status().isOk()).andReturn();
    }

    private Cookie issued(MvcResult result) {
        Cookie cookie = result.getResponse().getCookie(REMEMBER);
        assertThat(cookie).isNotNull();
        assertThat(cookie.getValue()).isNotBlank();
        assertThat(cookie.getMaxAge()).isEqualTo(Math.toIntExact(COOKIE_LIFETIME.toSeconds()));
        return cookie;
    }

    private MockHttpSession session(MvcResult result) {
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return session;
    }

    private void denied(Cookie cookie) throws Exception {
        MvcResult result = mvc.perform(get(ME).cookie(cookie)).andExpect(status().isUnauthorized()).andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
    }

    @Test
    void returningAfterThirtyMinutesNeedsOnlyThePersistentCookie() throws Exception {
        String email = signUp("return");
        MvcResult login = login(email, true);
        Cookie cookie = issued(login);
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getSecure()).isTrue();
        assertThat(cookie.getPath()).isEqualTo("/api");
        assertThat(cookie.getAttribute("SameSite")).isEqualToIgnoringCase("Lax");
        Number id = JsonPath.read(login.getResponse().getContentAsString(), "$.id");
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(cookie.getValue().getBytes(StandardCharsets.US_ASCII)));
        assertThat(jdbc.queryForObject("select token_hash from persistent_logins where user_id = ?", String.class, id))
                .isEqualTo(hash);
        MockHttpSession old = session(login);
        old.invalidate();

        time.advance(Duration.ofMinutes(31));
        mvc.perform(get(ME)).andExpect(status().isUnauthorized());
        MvcResult restored = mvc.perform(get(ME).cookie(cookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email)).andReturn();
        assertThat(session(restored).getId()).isNotEqualTo(old.getId());
    }

    @Test
    void firstForegroundReopenAfterNinetyOneDaysRestoresTheRightAccount() throws Exception {
        String email = signUp("day-91");
        MvcResult login = login(email, true);
        Cookie original = issued(login);
        MockHttpSession old = session(login);
        old.invalidate();

        time.advance(Duration.ofDays(91));
        mvc.perform(get(ME)).andExpect(status().isUnauthorized());
        MvcResult reopened = mvc.perform(get(ME).cookie(original)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email)).andReturn();
        assertThat(session(reopened).getId()).isNotEqualTo(old.getId());
        issued(reopened);
    }

    @ParameterizedTest
    @ValueSource(ints = {89, 91})
    void onlyStillValidPreUpgradeCredentialsCanRollOverToFourHundredDays(int reopenDay) throws Exception {
        String email = signUp("pre-upgrade-" + reopenDay);
        MvcResult login = login(email, true);
        Cookie original = issued(login);
        session(login).invalidate();
        Number id = JsonPath.read(login.getResponse().getContentAsString(), "$.id");
        Timestamp oldDeadline = Timestamp.from(time.now.plus(Duration.ofDays(90)));
        assertThat(jdbc.update("update persistent_logins set expires_at = ? where user_id = ?", oldDeadline, id))
                .isEqualTo(1);
        time.advance(Duration.ofDays(reopenDay));
        if (reopenDay > 90) {
            denied(original);
            return;
        }
        MvcResult restored = mvc.perform(get(ME).cookie(original)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email)).andReturn();
        Cookie renewed = issued(restored);
        time.advance(Duration.ofDays(2));
        mvc.perform(get(ME).cookie(renewed)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void foregroundUseExtendsThePersistentLoginPastItsOriginalDeadline() throws Exception {
        String email = signUp("renew");
        Cookie original = issued(login(email, true));
        time.advance(COOKIE_LIFETIME.minusDays(1));
        MvcResult result = mvc.perform(get(ME).cookie(original)).andExpect(status().isOk()).andReturn();
        Cookie renewed = issued(result);
        time.advance(Duration.ofDays(2));
        mvc.perform(get(ME).cookie(renewed)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void optOutAndLegacyLoginAreSessionOnly(boolean legacy) throws Exception {
        String email = signUp(legacy ? "legacy" : "optout");
        MvcResult login = login(email, legacy ? null : Boolean.FALSE);
        Cookie cookie = login.getResponse().getCookie(REMEMBER);
        if (cookie != null) {
            assertThat(cookie.getMaxAge()).isZero();
        }
        MockHttpSession session = session(login);
        mvc.perform(get(ME).session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
        time.advance(Duration.ofMinutes(31));
        mvc.perform(get(ME).session(session)).andExpect(status().isUnauthorized());
        mvc.perform(get(ME)).andExpect(status().isUnauthorized());
    }

    @Test
    void turningOffRememberMeClearsAndRevokesTheEarlierCookie() throws Exception {
        String email = signUp("disable");
        Cookie original = issued(login(email, true));
        MvcResult sessionOnly = login(email, false, original);
        assertThat(sessionOnly.getResponse().getCookie(REMEMBER)).isNotNull()
                .satisfies(c -> assertThat(c.getMaxAge()).isZero());
        denied(original);
        mvc.perform(get(ME).session(session(sessionOnly))).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void logoutRevokesEvenWhenTheOriginalSessionIsGone(boolean withSession) throws Exception {
        String email = signUp(withSession ? "logout-session" : "logout-cookie");
        MvcResult login = login(email, true);
        Cookie original = issued(login);
        MockHttpSession session = session(login);
        Number id = JsonPath.read(login.getResponse().getContentAsString(), "$.id");
        MockHttpServletRequestBuilder request = post("/api/auth/logout").cookie(original).header(HEADER, "fetch")
                .header("X-Planner-User", id.toString());
        if (withSession) {
            request.session(session);
        } else {
            session.invalidate();
        }

        MvcResult logout = mvc.perform(request).andExpect(status().isNoContent()).andReturn();
        assertThat(session.isInvalid()).isTrue();
        assertThat(logout.getResponse().getCookie(REMEMBER)).isNotNull()
                .satisfies(c -> assertThat(c.getMaxAge()).isZero());
        denied(original);
    }

    @Test
    void logoutAllEndsShortAndRememberedSessionsOnlyForThisAccount() throws Exception {
        String email = signUp("logout-all");
        MvcResult home = login(email, true);
        Cookie current = issued(home);
        MockHttpSession homeSession = session(home);
        MvcResult other = login(email, true);
        Cookie remote = issued(other);
        MockHttpSession classroom = session(login(email, false));
        Cookie unrelated = issued(login(signUp("logout-all-unrelated"), true));

        // A renewal is due, but the logout response must only expire the cookie.
        var headers = settingsHeaders(mvc, homeSession);
        Timestamp due = Timestamp.from(time.now.plus(COOKIE_LIFETIME).minus(Duration.ofHours(2)));
        assertThat(jdbc.update("update persistent_logins set expires_at = ? where user_id = ?",
                due, homeSession.getAttribute(LoginSession.USER_ID))).isEqualTo(2);
        var result = mvc.perform(post("/api/settings/logout-all").session(homeSession).cookie(current)
                        .headers(headers).header(HEADER, "fetch"))
                .andExpect(status().isNoContent()).andReturn();
        assertThat(homeSession.isInvalid()).isTrue();
        assertThat(result.getResponse().getCookies()).filteredOn(c -> c.getName().equals(REMEMBER))
                .singleElement().satisfies(c -> assertThat(c.getMaxAge()).isZero());
        denied(current);
        denied(remote);
        mvc.perform(get(ME).session(session(other)).cookie(remote)).andExpect(status().isUnauthorized());
        mvc.perform(get(ME).session(classroom)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_ENDED"));
        mvc.perform(get(ME).cookie(unrelated)).andExpect(status().isOk());
        var fresh = session(login(email, false));
        mvc.perform(get(ME).session(fresh)).andExpect(status().isOk());
        mvc.perform(post("/api/settings/logout-all").session(fresh).headers(headers).header(HEADER, "fetch"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("REAUTH_REQUIRED"));
    }

    @Test
    void logoutWithOnlyTheCookieStillChecksTheWriteHeaderAndAccount() throws Exception {
        String email = signUp("logout-guards");
        MvcResult login = login(email, true);
        Cookie cookie = issued(login);
        session(login).invalidate();
        mvc.perform(post("/api/auth/logout").cookie(cookie)).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/logout").cookie(cookie).header(HEADER, "fetch").header("X-Planner-User", "-1"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(get(ME).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void mismatchedSessionAndCookieCannotLogOutEitherAccount() throws Exception {
        String firstEmail = signUp("mismatch-first");
        MvcResult first = login(firstEmail, true);
        Cookie firstCookie = issued(first);
        String secondEmail = signUp("mismatch-second");
        Cookie secondCookie = issued(login(secondEmail, true));

        MvcResult mismatch = mvc.perform(post("/api/auth/logout").header(HEADER, "fetch")
                        .session(session(first)).cookie(secondCookie))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"))
                .andReturn();
        assertThat(mismatch.getResponse().getCookie(REMEMBER)).isNull();
        mvc.perform(get(ME).cookie(firstCookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(firstEmail));
        mvc.perform(get(ME).cookie(secondCookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(secondEmail));
    }

    @Test
    void changingPasswordRevokesPreviouslyIssuedCookiesOnBothDevices() throws Exception {
        String email = signUp("password");
        MvcResult home = login(email, true);
        Cookie homeCookie = issued(home);
        MvcResult other = login(email, true);
        Cookie otherDevice = issued(other);
        MockHttpSession homeSession = session(home);
        mvc.perform(put("/api/settings/password").session(homeSession).cookie(homeCookie).headers(settingsHeaders(mvc, homeSession)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"plan-test-88\"}"))
                .andExpect(status().isNoContent())
                .andExpect(header().string("X-Planner-Session-Ended", "true"));
        denied(homeCookie);
        denied(otherDevice);
        mvc.perform(get(ME).session(session(other)).cookie(otherDevice)).andExpect(status().isUnauthorized());
        mvc.perform(get(ME).session(homeSession)).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongAndExpiredCredentialsNeverStartASession() throws Exception {
        Cookie original = issued(login(signUp("expiry"), true));
        String value = original.getValue();
        String wrong = (value.charAt(0) == 'a' ? "b" : "a") + value.substring(1);
        denied(new Cookie(REMEMBER, wrong));
        time.advance(COOKIE_LIFETIME.plusSeconds(1));
        denied(original);
    }

    @Test
    void backgroundReadsDoNotRenewOrRecreateAnIdleSession() throws Exception {
        Cookie cookie = issued(login(signUp("background"), true));
        time.advance(COOKIE_LIFETIME.minusDays(1));
        MvcResult background = mvc.perform(get("/api/notifications").cookie(cookie)
                        .header(LoginCheckInterceptor.BACKGROUND_HEADER, "1"))
                .andExpect(status().isOk()).andReturn();
        assertThat(background.getRequest().getSession(false)).isNull();
        assertThat(background.getResponse().getCookie(REMEMBER)).isNull();
        time.advance(Duration.ofDays(2));
        denied(cookie);
    }
}
