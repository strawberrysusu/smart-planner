package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.Date;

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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.planner.config.TimeConfig;
import com.planner.support.TestAccounts;
import com.planner.user.UserRepository;

import jakarta.servlet.http.Cookie;

// 테스트는 H2, 합성 ID, 메모리 안에서 생성한 테스트 전용 키만 쓴다. Google 로그인·외부 키 조회가 필요하지 않다.
@SpringBootTest(properties = "server.servlet.session.cookie.secure=true")
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class GoogleAuthFlowTests {
    private static final String CLIENT = "123456789-test.apps.googleusercontent.com";
    private static final String BASE = "/api/auth/google/";
    private static final String ME = "/api/auth/me";
    private static final String COOKIE = "PLANNER_REMEMBER";

    @TestConfiguration(proxyBeanMethods = false)
    static class TestTime {
        private Instant now = Instant.parse("2030-01-01T00:00:00Z");
        private final RSAKey trusted;
        private final RSAKey unrelated;
        TestTime() throws JOSEException {
            trusted = new RSAKeyGenerator(2048).keyID("fixture-key").generate();
            unrelated = new RSAKeyGenerator(2048).keyID("fixture-key").generate();
        }
        @Bean @Primary GoogleLoginConfig fixtureConfig() { return new GoogleLoginConfig(CLIENT); }
        @Bean @Primary
        GoogleCredentialVerifier offlineVerifier(GoogleLoginConfig config, Clock clock) {
            return new GoogleCredentialVerifier(config, clock, new ImmutableJWKSet<>(new JWKSet(trusted.toPublicJWK())));
        }
        @Bean @Primary Clock flowClock() { return ((InstantSource) () -> now).withZone(TimeConfig.ZONE); }
        void advance(Duration duration) { now = now.plus(duration); }
    }

    @Autowired private MockMvc mvc;
    @Autowired private TestTime time;
    @Autowired private UserRepository users;
    @Autowired private GoogleNonceStore nonces;

    private static MockHttpServletRequestBuilder write(String path, String json) {
        return post(BASE + path).secure(true).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON).content(json);
    }
    private static MockHttpServletRequestBuilder submit(String credential, boolean remember) {
        return write("login", "{\"credential\":\"" + credential + "\",\"rememberMe\":" + remember + "}");
    }
    private static MockHttpServletRequestBuilder link(String credential) {
        return write("link", "{\"credential\":\"" + credential + "\"}");
    }
    private record Challenge(MockHttpSession session, String nonce) {}
    private Challenge issue(String purpose, MockHttpSession existing) throws Exception {
        var request = write("nonce", "{\"purpose\":\"" + purpose + "\"}");
        if (existing != null) {
            request.session(existing);
            if ("link".equals(purpose)) request.header("X-Planner-User", existing.getAttribute(LoginSession.USER_ID));
        }
        MvcResult result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        String value = JsonPath.read(result.getResponse().getContentAsString(), "$.nonce");
        assertThat(value).isNotBlank();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return new Challenge(session, value);
    }
    private void assertAnonymous(MockHttpSession session) throws Exception {
        var request = get(ME);
        if (session != null && !session.isInvalid()) request.session(session);
        mvc.perform(request).andExpect(status().isUnauthorized());
    }

    @Test
    void publicConfigEnablesOnlyTheSyntheticClientWithoutStartingASession() throws Exception {
        MvcResult result = mvc.perform(get(BASE + "config")).andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.clientId").value(CLIENT)).andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
    }

    @Test
    void anonymousCannotInspectStatusRequestLinkNonceOrLink() throws Exception {
        mvc.perform(get(BASE + "status")).andExpect(status().isUnauthorized());
        mvc.perform(write("nonce", "{\"purpose\":\"link\"}")).andExpect(status().isUnauthorized());
        mvc.perform(link("unverified")).andExpect(status().isUnauthorized());
    }

    @Test
    void csrfHeaderIsStillRequiredForAllThreeWrites() throws Exception {
        for (String path : new String[]{"nonce", "login", "link"}) {
            mvc.perform(post(BASE + path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("잘못된 요청입니다."));
        }
    }

    private String signed(String label, String nonce, RSAKey signingKey) throws JOSEException {
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer("https://accounts.google.com").audience(CLIENT)
                .subject("fixture-subject-" + label).claim("email", email(label)).claim("email_verified", true)
                .issueTime(Date.from(time.now)).expirationTime(Date.from(time.now.plusSeconds(3600)))
                .claim("nonce", nonce).build();
        SignedJWT token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("fixture-key").build(), claims);
        token.sign(new RSASSASigner(signingKey));
        return token.serialize();
    }

    private String verified(String label, String nonce) throws JOSEException {
        return signed(label, nonce, time.trusted);
    }

    private static String email(String label) { return "google-fixture-" + label + "@example.com"; }

    @Test
    void signedCredentialForOneSessionIsNotAcceptedByAnother() throws Exception {
        Challenge first = issue("login", null);
        Challenge second = issue("login", null);
        assertThat(second.nonce()).isNotEqualTo(first.nonce());
        String credential = verified("binding", first.nonce());
        mvc.perform(submit(credential, false).session(second.session())).andExpect(status().isUnauthorized());
        assertAnonymous(second.session());
        assertThat(users.existsByEmail(email("binding"))).isFalse();
        mvc.perform(submit(credential, false).session(first.session())).andExpect(status().isOk());
    }

    @Test
    void previouslyConsumedLinkChallengeIsNotAcceptedTwiceInSameSession() throws Exception {
        String label = "once";
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        Object id = session.getAttribute(LoginSession.USER_ID);
        Challenge challenge = issue("link", session);
        String credential = verified(label, challenge.nonce());
        mvc.perform(link(credential).session(session).header("X-Planner-User", id)).andExpect(status().isNoContent());
        mvc.perform(link(credential).session(session).header("X-Planner-User", id)).andExpect(status().isUnauthorized());
        mvc.perform(get(ME).session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
    }

    @Test
    void expiredChallengeCannotCreateLoginOrPersistentCookie() throws Exception {
        Challenge challenge = issue("login", null);
        String credential = verified("expired", challenge.nonce());
        time.advance(Duration.ofMinutes(5).plusSeconds(1));
        var denied = mvc.perform(submit(credential, true).session(challenge.session()))
                .andExpect(status().isUnauthorized()).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(challenge.session());
        assertThat(users.existsByEmail(email("expired"))).isFalse();
    }

    @Test
    void loginAndLinkNoncesAreNotInterchangeableInTheSameSession() {
        // 실제 HTTP에서는 인증 전후 세션 ID도 달라진다. 같은 세션으로 고정하여 용도 자체의 검사를 분리한다.
        var session = new MockHttpSession();
        Long owner = 1L;
        session.setAttribute(LoginSession.USER_ID, owner);
        String login = nonces.issue(session, GoogleNonceStore.Purpose.LOGIN, null);
        assertThatThrownBy(() -> nonces.take(session, GoogleNonceStore.Purpose.LINK, owner))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
        String link = nonces.issue(session, GoogleNonceStore.Purpose.LINK, owner);
        var linkChallenge = nonces.take(session, GoogleNonceStore.Purpose.LINK, owner);
        var loginChallenge = nonces.take(session, GoogleNonceStore.Purpose.LOGIN, null);
        assertThatThrownBy(() -> nonces.match(linkChallenge, login)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> nonces.match(loginChallenge, link)).isInstanceOf(ResponseStatusException.class);
        nonces.match(linkChallenge, link);
        nonces.match(loginChallenge, login);
    }

    @Test
    void missingOrMismatchedPageAccountCannotIssueLinkNonceOrSubmitLink() throws Exception {
        String label = "account";
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        mvc.perform(write("nonce", "{\"purpose\":\"link\"}").session(session)).andExpect(status().isConflict());
        mvc.perform(write("nonce", "{\"purpose\":\"link\"}").session(session).header("X-Planner-User", -1))
                .andExpect(status().isConflict());
        Challenge challenge = issue("link", session);
        String credential = verified(label, challenge.nonce());
        mvc.perform(link(credential).session(session)).andExpect(status().isConflict());
        mvc.perform(link(credential).session(session).header("X-Planner-User", -1)).andExpect(status().isConflict());
    }

    @Test
    void linkedIdentityReturnsTheOriginalLocalUserIdOnFreshGoogleLogin() throws Exception {
        String label = "linked";
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        Object id = session.getAttribute(LoginSession.USER_ID);
        mvc.perform(get(BASE + "status").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(false));
        // 같은 이메일이 있어도 로그인 요청만으로는 가입된 로컬 계정에 연결되지 않는다.
        Challenge beforeLink = issue("login", null);
        mvc.perform(submit(verified(label, beforeLink.nonce()), true).session(beforeLink.session()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GOOGLE_LINK_REQUIRED"));
        assertAnonymous(beforeLink.session());
        Challenge link = issue("link", session);
        mvc.perform(link(verified(label, link.nonce())).session(session).header("X-Planner-User", id))
                .andExpect(status().isNoContent());
        mvc.perform(get(BASE + "status").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(true));
        session.invalidate();
        Challenge login = issue("login", null);
        var result = mvc.perform(submit(verified(label, login.nonce()), false).session(login.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andReturn();
        mvc.perform(get(ME).session((MockHttpSession) result.getRequest().getSession(false)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void googleLoginRotatesSessionAndHonorsRememberMe(boolean remember) throws Exception {
        String label = remember ? "remember" : "session-only";
        Challenge login = issue("login", null);
        var result = mvc.perform(submit(verified(label, login.nonce()), remember).session(login.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email(label))).andReturn();
        var loggedIn = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(loggedIn).isNotNull();
        assertThat(login.session().isInvalid()).isTrue();
        assertThat(loggedIn.getId()).isNotEqualTo(login.session().getId());
        mvc.perform(get(ME).session(loggedIn)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email(label)));
        loggedIn.invalidate();
        Cookie cookie = result.getResponse().getCookie(COOKIE);
        if (remember) {
            assertThat(cookie).isNotNull();
            assertThat(cookie.getMaxAge()).isPositive();
            assertThat(cookie.isHttpOnly()).isTrue();
            mvc.perform(get(ME).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email(label)));
        } else {
            if (cookie != null) assertThat(cookie.getMaxAge()).isZero();
            assertAnonymous(null);
        }
    }

    @Test
    void googleLoginCannotReplaceAnExistingSessionOrRememberedAccount() throws Exception {
        String label = "current-owner";
        Challenge initial = issue("login", null);
        var first = mvc.perform(submit(verified(label, initial.nonce()), true).session(initial.session()))
                .andExpect(status().isOk()).andReturn();
        Cookie remembered = first.getResponse().getCookie(COOKIE);
        var existing = (MockHttpSession) first.getRequest().getSession(false);
        assertThat(remembered).isNotNull();
        mvc.perform(write("nonce", "{\"purpose\":\"login\"}").session(existing))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(write("nonce", "{\"purpose\":\"login\"}").cookie(remembered))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        // 다른 탭이 익명 상태에서 시작했더라도 제출 전에 이미 로그인되었다면 전환을 중단한다.
        Challenge pending = issue("login", null);
        var other = verified("other-account", pending.nonce());
        mvc.perform(submit(other, false).session(existing))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(submit(other, false).session(pending.session()).cookie(remembered))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(get(ME).session(existing)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email(label)));
        mvc.perform(get(ME).cookie(remembered)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email(label)));
        assertThat(users.existsByEmail(email("other-account"))).isFalse();
    }

    @Test
    void untrustedSignatureLeavesNoUserLoginOrRememberCookie() throws Exception {
        Challenge challenge = issue("login", null);
        long before = users.count();
        String rejected = signed("rejected", challenge.nonce(), time.unrelated);
        var result = mvc.perform(submit(rejected, true).session(challenge.session())).andExpect(status().isUnauthorized()).andReturn();
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous((MockHttpSession) result.getRequest().getSession(false));
        assertThat(users.count()).isEqualTo(before);
    }
}
