package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.HttpHeaders;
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
import com.planner.account.AccountDeletionService;
import com.planner.config.TimeConfig;
import com.planner.notification.ReminderMailer;
import com.planner.support.TestAccounts;
import com.planner.user.UserRepository;

import jakarta.servlet.http.Cookie;

@SpringBootTest(properties = "server.servlet.session.cookie.secure=true")
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class GoogleAuthFlowTests {
    private static final String CLIENT = "123456789-test.apps.googleusercontent.com";
    private static final String BASE = "/api/auth/google/";
    private static final String ME = "/api/auth/me";
    private static final String COOKIE = "PLANNER_REMEMBER";
    private static final String PAGE_USER = "X-Planner-User";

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

    @Test
    void gisStyleNonceMatchesEntryScriptAndChangesOnEveryResponse() throws Exception {
        String previous = "";
        for (int i = 0; i < 2; i++) {
            var response = mvc.perform(get("/index.html")).andExpect(status().isOk()).andReturn().getResponse();
            String policy = response.getHeader("Content-Security-Policy");
            var match = java.util.regex.Pattern.compile("style-src 'self' 'nonce-([A-Za-z0-9+/]{24})'").matcher(policy);
            assertThat(match.find()).isTrue();
            String nonce = match.group(1);
            assertThat(nonce).isNotEqualTo(previous);
            assertThat(response.getContentAsString()).contains("<script nonce=\"" + nonce + "\" type=\"module\"");
            assertThat(policy).doesNotContain("unsafe-inline", "unsafe-eval");
            previous = nonce;
        }
    }
    @Autowired private TestTime time;
    @Autowired private UserRepository users;
    @Autowired private AccountDeletionService deletions;
    @Autowired private GoogleNonceStore nonces;
    @MockitoBean private ReminderMailer mailer;
    private final Map<MockHttpSession, HttpHeaders> googleProofs = new IdentityHashMap<>();
    private final List<ReminderMailer.OutboxMail> signupOutbox = new CopyOnWriteArrayList<>();

    @BeforeEach
    void startNewGoogleRequestLimitWindow() {
        time.advance(Duration.ofMinutes(1));
        when(mailer.isVerificationMailAvailable()).thenReturn(true);
        when(mailer.outboxEnabled()).thenReturn(true);
        when(mailer.outboxMessages()).thenAnswer(invocation -> List.copyOf(signupOutbox));
        doAnswer(invocation -> {
            signupOutbox.add(new ReminderMailer.OutboxMail(System.currentTimeMillis(), "signup",
                    invocation.getArgument(0), "subject", "text", null, invocation.getArgument(1)));
            return null;
        }).when(mailer).sendSignupCode(anyString(), anyString());
    }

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
            if ("link".equals(purpose) || "pair".equals(purpose) || "reauth".equals(purpose)) {
                request.header(PAGE_USER, existing.getAttribute(LoginSession.USER_ID));
            }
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
    void csrfHeaderIsRequiredForAllGoogleWrites() throws Exception {
        for (String path : new String[]{"nonce", "login", "signup", "connect", "confirm", "link", "link/confirm",
                "pair", "unpair", "choose"}) {
            mvc.perform(post(BASE + path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("잘못된 요청입니다."));
        }
    }

    private String signed(String label, String nonce, RSAKey signingKey) throws JOSEException {
        return signed(label, email(label), nonce, signingKey);
    }

    private String signed(String label, String verifiedEmail, String nonce, RSAKey signingKey) throws JOSEException {
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer("https://accounts.google.com").audience(CLIENT)
                .subject("fixture-subject-" + label).claim("email", verifiedEmail).claim("email_verified", true)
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
        var pending = requestSignup("binding", first.session(), credential, false);
        completeSignup(pending, false);
    }

    @Test
    void recoveryRequiresFreshGoogleIdentityAndOriginalSubjectEvenForTheSameEmail() throws Exception {
        String label = "restore-google";
        var previous = completeSignup(requestSignup(label), false);
        Long id = (Long) previous.getRequest().getSession(false).getAttribute(LoginSession.USER_ID);
        var old = issue("login", null);
        String oldCredential = verified(label, old.nonce());
        time.advance(Duration.ofSeconds(2));
        deletions.requestDeletion(id);
        mvc.perform(submit(oldCredential, true).session(old.session())).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.recoveryTicket").doesNotExist());
        var wrong = issue("login", null);
        String sameEmail = signed("restore-other-subject", email(label), wrong.nonce(), time.trusted);
        mvc.perform(submit(sameEmail, true).session(wrong.session())).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"))
                .andExpect(jsonPath("$.message").value("탈퇴를 신청한 계정이에요. 비밀번호나 이메일 인증번호로 로그인해 주세요."))
                .andExpect(jsonPath("$.recoveryTicket").doesNotExist());
        var login = issue("login", null);
        String credential = verified(label, login.nonce());
        var offer = mvc.perform(submit(credential, true).session(login.session())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_RECOVERY_REQUIRED")).andReturn();
        assertThat(offer.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(login.session());
        mvc.perform(submit(credential, true).session(login.session())).andExpect(status().isUnauthorized());
        String ticket = JsonPath.read(offer.getResponse().getContentAsString(), "$.recoveryTicket");
        var restored = mvc.perform(post("/api/auth/recover").session(login.session()).secure(true)
                        .header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recoveryTicket\":\"" + ticket + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andReturn();
        var session = (MockHttpSession) restored.getRequest().getSession(false);
        mvc.perform(get(BASE + "status").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(true));
        var again = issue("login", null);
        mvc.perform(submit(verified(label, again.nonce()), false).session(again.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
    }

    @Test
    void pendingGoogleIdentityCannotBePairedFromAnotherAccount() throws Exception {
        var accounts = existingUsers("restore-pair");
        deletions.requestDeletion((Long) accounts.google().getAttribute(LoginSession.USER_ID));
        var local = accounts.local();
        var request = pair(pairCredential(local, accounts.label()), accounts.alternateEmail(), PASSWORD);
        mvc.perform(asSettings(local, request)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GOOGLE_PAIR_CONFLICT"));
        mvc.perform(as(local, get(BASE + "pair"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(false));
    }

    @Test
    void previouslyConsumedLinkChallengeIsNotAcceptedTwiceInSameSession() throws Exception {
        String label = "once";
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        Object id = session.getAttribute(LoginSession.USER_ID);
        Challenge challenge = issue("link", session);
        String credential = verified(label, challenge.nonce());
        mvc.perform(asSettings(session, link(credential))).andExpect(status().isNoContent());
        mvc.perform(asSettings(session, link(credential))).andExpect(status().isUnauthorized());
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

    private void assertUnlinked(MockHttpSession local) throws Exception {
        mvc.perform(get(BASE + "status").session(local)).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(false));
    }

    @Test
    void googleSubmissionsShareOneIpLimitAndCountEachRequestOnce() throws Exception {
        var local = TestAccounts.signUpAndLogin(mvc, email("submit-limit"), "기존회원");
        var pending = requestSignup("submit-retry");
        for (int round = 0; round < 4; round++) {
            for (String path : new String[]{"confirm", "signup", "connect", "choose"}) {
                mvc.perform(write(path, "{}")).andExpect(status().isConflict());
            }
            mvc.perform(asSettings(local, write("link/confirm", "{}"))).andExpect(status().isConflict());
            mvc.perform(asSettings(local, write("pair", "{}"))).andExpect(status().isUnauthorized());
            mvc.perform(asSettings(local, unpair(1))).andExpect(status().isConflict());
        }
        mvc.perform(asSettings(local, link("invalid"))).andExpect(status().isUnauthorized());

        for (var request : new MockHttpServletRequestBuilder[]{
                signup(pending.ticket(), true).session(pending.session()), write("confirm", "{}"),
                write("connect", "{}"), write("choose", "{}"), write("login", "{}"),
                asSettings(local, write("link/confirm", "{}")), asSettings(local, write("pair", "{}")),
                asSettings(local, unpair(1)), asSettings(local, link("invalid"))}) {
            mvc.perform(request).andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "60"));
        }
        assertAnonymous(pending.session());
        assertThat(users.existsByEmail(email(pending.label()))).isFalse();
        mvc.perform(write("choose", "{}").with(req -> { req.setRemoteAddr("192.0.2.1"); return req; }))
                .andExpect(status().isConflict());
        time.advance(Duration.ofMinutes(1));
        completeSignup(pending, true);
    }

    @Test
    void pairLookupSharesTheNonceLimitButNotTheSubmissionLimit() throws Exception {
        var local = TestAccounts.signUpAndLogin(mvc, email("lookup-limit"), "기존회원");
        var pending = requestSignup("lookup-signup");
        for (int i = 1; i < 60; i++) {
            mvc.perform(as(local, get(BASE + "pair"))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.linked").value(false));
        }
        mvc.perform(as(local, get(BASE + "pair"))).andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "60"));
        mvc.perform(write("nonce", "{\"purpose\":\"login\"}")).andExpect(status().isTooManyRequests());
        mvc.perform(get(BASE + "config")).andExpect(status().isOk());
        completeSignup(pending, false);
    }

    private record PendingSignup(MockHttpSession session, String ticket, String label) {}

    private PendingSignup requestSignup(String label) throws Exception {
        Challenge login = issue("login", null);
        return requestSignup(label, login.session(), verified(label, login.nonce()), true);
    }

    private PendingSignup requestSignup(String label, MockHttpSession session, String credential, boolean remember) throws Exception {
        long before = users.count();
        var result = mvc.perform(submit(credential, remember).session(session))
                .andExpect(status().isConflict())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("GOOGLE_SIGNUP_REQUIRED"))
                .andExpect(jsonPath("$.message").isString()).andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.email").value(email(label)))
                .andExpect(jsonPath("$.linkTicket").doesNotExist())
                .andExpect(jsonPath("$.signupTicket").isString()).andReturn();
        String ticket = JsonPath.read(result.getResponse().getContentAsString(), "$.signupTicket");
        assertThat(ticket).isNotBlank();
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(session);
        assertThat(users.count()).isEqualTo(before);
        assertThat(users.existsByEmail(email(label))).isFalse();
        return new PendingSignup(session, ticket, label);
    }

    private static MockHttpServletRequestBuilder signup(String ticket, boolean remember) {
        return write("signup", """
                {"signupTicket":"%s","rememberMe":%s}
                """.formatted(ticket, remember));
    }

    private MvcResult completeSignup(PendingSignup pending, boolean remember) throws Exception {
        long before = users.count();
        String expectedEmail = email(pending.label());
        var result = mvc.perform(signup(pending.ticket(), remember).session(pending.session()))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value(expectedEmail)).andReturn();
        assertThat(users.count()).isEqualTo(before + 1);
        Long id = users.findByEmail(expectedEmail).orElseThrow().getId();
        Number responseId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        assertThat(responseId.longValue()).isEqualTo(id);
        var loggedIn = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(loggedIn).isNotNull();
        mvc.perform(get(ME).session(loggedIn)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        mvc.perform(get(BASE + "status").session(loggedIn)).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(true));
        return result;
    }

    private record PendingLink(MockHttpSession session, String ticket) {}

    private PendingLink requestLink(String label) throws Exception {
        Challenge login = issue("login", null);
        var result = mvc.perform(submit(verified(label, login.nonce()), true).session(login.session()))
                .andExpect(status().isConflict())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("GOOGLE_LINK_REQUIRED"))
                .andExpect(jsonPath("$.email").value(email(label)))
                .andExpect(jsonPath("$.message").isString()).andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.signupTicket").doesNotExist())
                .andExpect(jsonPath("$.linkTicket").isString()).andReturn();
        String ticket = JsonPath.read(result.getResponse().getContentAsString(), "$.linkTicket");
        assertThat(ticket).isNotBlank();
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(login.session());
        return new PendingLink(login.session(), ticket);
    }

    private static MockHttpServletRequestBuilder confirm(String ticket, String password, boolean remember) {
        return write("confirm", """
                {"linkTicket":"%s","password":"%s","rememberMe":%s}
                """.formatted(ticket, password, remember));
    }

    private void expectExpiredTicket(MockHttpSession session, String ticket) throws Exception {
        var result = mvc.perform(confirm(ticket, PASSWORD, true).session(session))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GOOGLE_LINK_EXPIRED")).andReturn();
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(session);
    }

    private void expectSignupDenied(MockHttpSession session, String ticket, String code) throws Exception {
        long before = users.count();
        var request = signup(ticket, true);
        if (session != null) request.session(session);
        var denied = mvc.perform(request).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(code)).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous((MockHttpSession) denied.getRequest().getSession(false));
        assertThat(users.count()).isEqualTo(before);
    }

    @Test
    void signupRequiresTheIssuingSessionAndTheExactTicket() throws Exception {
        var pending = requestSignup("signup-binding");
        String ticket = pending.ticket();
        expectSignupDenied(null, ticket, "GOOGLE_SIGNUP_EXPIRED");
        expectSignupDenied(new MockHttpSession(), ticket, "GOOGLE_SIGNUP_EXPIRED");
        String altered = tampered(ticket);
        expectSignupDenied(pending.session(), altered, "GOOGLE_SIGNUP_EXPIRED");
        assertThat(users.existsByEmail(email(pending.label()))).isFalse();
    }

    @Test
    void signupTicketExpiresAtFiveMinutes() throws Exception {
        var pending = requestSignup("signup-expiry");
        time.advance(Duration.ofMinutes(5));
        expectSignupDenied(pending.session(), pending.ticket(), "GOOGLE_SIGNUP_EXPIRED");
    }

    @Test
    void signupAndLinkTicketsAreNotInterchangeable() throws Exception {
        String localLabel = "signup-link";
        var local = TestAccounts.signUpAndLogin(mvc, email(localLabel), "테스트");
        var link = requestLink(localLabel);
        expectSignupDenied(link.session(), link.ticket(), "GOOGLE_SIGNUP_EXPIRED");
        assertUnlinked(local);

        var pending = requestSignup("signup-confirm");
        expectExpiredTicket(pending.session(), pending.ticket());
        assertThat(users.existsByEmail(email(pending.label()))).isFalse();
    }

    @Test
    void reissuingLoginInTheSameSessionReplacesTheSignupTicket() throws Exception {
        var old = requestSignup("signup-old");
        Challenge next = issue("login", old.session());
        expectSignupDenied(old.session(), old.ticket(), "GOOGLE_SIGNUP_EXPIRED");
        String label = "signup-new";
        var replacement = requestSignup(label, next.session(), verified(label, next.nonce()), false);
        assertThat(replacement.ticket()).isNotEqualTo(old.ticket());
        expectSignupDenied(old.session(), old.ticket(), "GOOGLE_SIGNUP_EXPIRED");
        completeSignup(replacement, false);
        assertThat(users.existsByEmail(email(old.label()))).isFalse();
        expectSignupDenied(new MockHttpSession(), replacement.ticket(), "GOOGLE_SIGNUP_EXPIRED");
    }

    @Test
    void signupCannotClaimAnEmailRegisteredAfterThePrompt() throws Exception {
        var pending = requestSignup("signup-email-race");
        var local = TestAccounts.signUpAndLogin(mvc, email(pending.label()), "테스트");
        expectSignupDenied(pending.session(), pending.ticket(), "GOOGLE_SIGNUP_CONFLICT");
        assertUnlinked(local);
        requestLink(pending.label());
    }

    @Test
    void signupCannotClaimASubjectLinkedAfterThePromptEvenWhenTheEmailIsFree() throws Exception {
        var pending = requestSignup("signup-subject-race");
        String ownerEmail = email("signup-subject-owner");
        var local = TestAccounts.signUpAndLogin(mvc, ownerEmail, "테스트");
        Object ownerId = local.getAttribute(LoginSession.USER_ID);
        Challenge challenge = issue("link", local);
        String credential = signed(pending.label(), ownerEmail, challenge.nonce(), time.trusted);
        mvc.perform(asSettings(local, link(credential)))
                .andExpect(status().isNoContent());

        expectSignupDenied(pending.session(), pending.ticket(), "GOOGLE_SIGNUP_CONFLICT");
        assertThat(users.existsByEmail(email(pending.label()))).isFalse();
        Challenge login = issue("login", null);
        mvc.perform(submit(verified(pending.label(), login.nonce()), false).session(login.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(ownerId))
                .andExpect(jsonPath("$.email").value(ownerEmail));
    }

    private record PlannerData(Object userId, long userCount, Number scheduleId, Number teamId) {}

    private PlannerData createPlannerData(MockHttpSession local) throws Exception {
        var schedule = mvc.perform(post("/api/schedules").session(local).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"date":"2030-01-15","startTime":"09:00","title":"개인 일정","privateToMe":true}
                                """))
                .andExpect(status().isCreated()).andReturn();
        Number scheduleId = JsonPath.read(schedule.getResponse().getContentAsString(), "$.id");
        var team = mvc.perform(post("/api/teams").session(local).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"기존 팀\"}"))
                .andExpect(status().isCreated()).andReturn();
        Number teamId = JsonPath.read(team.getResponse().getContentAsString(), "$.team.id");
        return new PlannerData(local.getAttribute(LoginSession.USER_ID), users.count(), scheduleId, teamId);
    }

    private void assertPlannerData(MockHttpSession fresh, PlannerData data) throws Exception {
        mvc.perform(get(ME).session(fresh)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(data.userId()));
        mvc.perform(get(BASE + "status").session(fresh)).andExpect(status().isOk()).andExpect(jsonPath("$.linked").value(true));
        mvc.perform(get("/api/calendar").session(fresh).param("month", "2030-01"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.schedules.length()").value(1))
                .andExpect(jsonPath("$.schedules[0].id").value(data.scheduleId()))
                .andExpect(jsonPath("$.schedules[0].title").value("개인 일정"))
                .andExpect(jsonPath("$.schedules[0].privateToMe").value(true));
        mvc.perform(get("/api/teams/me").session(fresh)).andExpect(status().isOk())
                .andExpect(jsonPath("$.team.id").value(data.teamId())).andExpect(jsonPath("$.team.name").value("기존 팀"))
                .andExpect(jsonPath("$.team.members[0].id").value(data.userId()));
        assertThat(users.count()).isEqualTo(data.userCount());
    }

    @Test
    void passwordConfirmationPreservesOriginalUserPrivateScheduleAndTeamOnFreshGoogleLogin() throws Exception {
        String label = "confirmed";
        var local = TestAccounts.surveyed(mvc, email(label), "테스트", "STUDENT", "TEAM");
        Object userId = local.getAttribute(LoginSession.USER_ID);
        var data = createPlannerData(local);
        local.invalidate();

        PendingLink pending = requestLink(label);
        var confirmed = mvc.perform(confirm(pending.ticket(), PASSWORD, false).session(pending.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(userId))
                .andExpect(jsonPath("$.email").value(email(label))).andExpect(jsonPath("$.nickname").value("테스트"))
                .andExpect(jsonPath("$.situation").value("STUDENT")).andExpect(jsonPath("$.useType").value("TEAM"))
                .andReturn();
        assertThat(confirmed.getResponse().getCookie(COOKIE)).isNull();
        assertThat(pending.session().isInvalid()).isTrue();
        var linked = (MockHttpSession) confirmed.getRequest().getSession(false);
        mvc.perform(get(BASE + "status").session(linked)).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(true));
        linked.invalidate();
        expectExpiredTicket(new MockHttpSession(), pending.ticket());

        Challenge login = issue("login", null);
        var result = mvc.perform(submit(verified(label, login.nonce()), false).session(login.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(userId)).andReturn();
        var fresh = (MockHttpSession) result.getRequest().getSession(false);
        assertPlannerData(fresh, data);
    }

    private static String localEmail(String label) { return "planner-fixture-" + label + "@naver.com"; }

    private static MockHttpServletRequestBuilder connect(String ticket, String email, String password, boolean remember) {
        return write("connect", """
                {"signupTicket":"%s","email":"%s","password":"%s","rememberMe":%s}
                """.formatted(ticket, email, password, remember));
    }

    private static MockHttpServletRequestBuilder confirmLink(String ticket, String password) {
        return write("link/confirm", """
                {"linkTicket":"%s","password":"%s"}
                """.formatted(ticket, password));
    }

    private String requestDifferentEmailLink(MockHttpSession local, String label) throws Exception {
        String credential = verified(label, issue("link", local).nonce());
        var prompt = mvc.perform(asSettings(local, link(credential)))
                .andExpect(status().isConflict()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("GOOGLE_DIFFERENT_EMAIL"))
                .andExpect(jsonPath("$.email").value(email(label)))
                .andExpect(jsonPath("$.signupTicket").doesNotExist()).andExpect(jsonPath("$.linkTicket").isString()).andReturn();
        String ticket = JsonPath.read(prompt.getResponse().getContentAsString(), "$.linkTicket");
        assertThat(ticket).isNotBlank();
        assertThat(prompt.getResponse().getCookie(COOKIE)).isNull();
        assertUnlinked(local);
        return ticket;
    }

    private static MockHttpServletRequestBuilder passwordLogin(String email) {
        return post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"%s"}
                """.formatted(email, PASSWORD));
    }

    private MockHttpSession loginWithPassword(String email) throws Exception {
        var result = mvc.perform(passwordLogin(email)).andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private void assertBothLogins(String label, PlannerData data) throws Exception {
        var login = issue("login", null);
        var google = submit(verified(label, login.nonce()), false).session(login.session());
        for (var request : new MockHttpServletRequestBuilder[]{google, passwordLogin(localEmail(label))}) {
            var result = mvc.perform(request).andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(data.userId())).andExpect(jsonPath("$.email").value(localEmail(label)))
                    .andExpect(jsonPath("$.nickname").value("기존회원")).andExpect(jsonPath("$.situation").value("STUDENT"))
                    .andExpect(jsonPath("$.useType").value("TEAM")).andReturn();
            var session = (MockHttpSession) result.getRequest().getSession(false);
            assertPlannerData(session, data);
            session.invalidate();
        }
        assertThat(users.existsByEmail(email(label))).isFalse();
    }

    private void expectInvalidPassword(MockHttpServletRequestBuilder request) throws Exception {
        var denied = mvc.perform(request).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GOOGLE_PASSWORD_INVALID")).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void signupTicketCanConnectAnExistingMemberWithoutCreatingAnotherUser(boolean remember) throws Exception {
        String label = "connect-" + remember;
        String target = localEmail(label);
        var local = TestAccounts.surveyed(mvc, target, "기존회원", "STUDENT", "TEAM");
        var data = createPlannerData(local);
        var login = issue("login", null);
        var pending = requestSignup(label, login.session(), verified(label, login.nonce()), !remember);
        String ticket = pending.ticket();
        expectInvalidPassword(connect(ticket, localEmail("missing"), PASSWORD, true).session(pending.session()));
        expectInvalidPassword(connect(ticket, target, "wrong-password", true).session(pending.session()));
        assertAnonymous(pending.session());
        assertUnlinked(local);

        time.advance(Duration.ofMinutes(5).minusSeconds(1));
        var connected = mvc.perform(connect(ticket, target, PASSWORD, remember).session(pending.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(data.userId()))
                .andExpect(jsonPath("$.email").value(target)).andExpect(jsonPath("$.nickname").value("기존회원"))
                .andExpect(jsonPath("$.situation").value("STUDENT")).andExpect(jsonPath("$.useType").value("TEAM")).andReturn();
        assertSessionAndRememberMe(pending.session(), connected, target, remember);
        assertBothLogins(label, data);
    }

    @Test
    void signedInMemberCanRetryDifferentEmailLinkWithoutChangingTheSessionOrPlannerData() throws Exception {
        String label = "manual-link";
        var local = TestAccounts.surveyed(mvc, localEmail(label), "기존회원", "STUDENT", "TEAM");
        var data = createPlannerData(local);
        String ticket = requestDifferentEmailLink(local, label);
        expectInvalidPassword(asSettings(local, confirmLink(ticket, "wrong-password")));
        assertUnlinked(local);
        time.advance(Duration.ofMinutes(5).minusSeconds(1));
        var linked = mvc.perform(asSettings(local, confirmLink(ticket, PASSWORD))).andExpect(status().isNoContent()).andReturn();
        assertThat(linked.getResponse().getCookie(COOKIE)).isNull();
        mvc.perform(asSettings(local, confirmLink(ticket, PASSWORD))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GOOGLE_LINK_EXPIRED"));
        assertPlannerData(local, data);
        local.invalidate();
        assertBothLogins(label, data);
    }

    private static String tampered(String ticket) {
        return (ticket.startsWith("a") ? "b" : "a") + ticket.substring(1);
    }

    private void expectConnectDenied(MockHttpSession session, String ticket, String target) throws Exception {
        var denied = mvc.perform(connect(ticket, target, PASSWORD, true).session(session))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GOOGLE_LINK_EXPIRED")).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(session);
    }

    @Test
    void connectRequiresAnExactUnexpiredSignupTicketInItsOriginalAnonymousSession() throws Exception {
        String target = localEmail("connect-binding");
        var local = TestAccounts.signUpAndLogin(mvc, target, "기존회원");
        var pending = requestSignup("connect-binding");
        var remembered = completeSignup(requestSignup("connect-remembered"), true).getResponse().getCookie(COOKIE);
        mvc.perform(connect(pending.ticket(), target, PASSWORD, false).session(pending.session()).cookie(remembered))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(get(ME).cookie(remembered)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email("connect-remembered")));
        expectConnectDenied(new MockHttpSession(), pending.ticket(), target);
        expectConnectDenied(pending.session(), tampered(pending.ticket()), target);
        time.advance(Duration.ofMinutes(5));
        expectConnectDenied(pending.session(), pending.ticket(), target);
        assertUnlinked(local);
        assertThat(users.existsByEmail(email(pending.label()))).isFalse();
    }

    @Test
    void manualConfirmationRequiresTheIssuingLoginSessionPageUserAndExactTicketForFiveMinutes() throws Exception {
        String target = localEmail("manual-binding");
        var local = TestAccounts.signUpAndLogin(mvc, target, "기존회원");
        var sameMember = loginWithPassword(target);
        String ticket = requestDifferentEmailLink(local, "manual-binding");
        mvc.perform(confirmLink(ticket, PASSWORD).header(PAGE_USER, local.getAttribute(LoginSession.USER_ID)))
                .andExpect(status().isUnauthorized());
        mvc.perform(confirmLink(ticket, PASSWORD).session(local)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(confirmLink(ticket, PASSWORD).session(local).header(PAGE_USER, -1)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(asSettings(sameMember, confirmLink(ticket, PASSWORD))).andExpect(status().isConflict());
        mvc.perform(asSettings(local, confirmLink(tampered(ticket), PASSWORD))).andExpect(status().isConflict());
        time.advance(Duration.ofMinutes(5));
        mvc.perform(asSettings(local, confirmLink(ticket, PASSWORD))).andExpect(status().isConflict());
        assertUnlinked(local);
    }

    @Test
    void signupAndAnonymousConfirmationCannotSubstituteForManualLinkOrEachOther() throws Exception {
        String label = "link-purpose";
        String target = localEmail(label);
        var local = TestAccounts.signUpAndLogin(mvc, target, "기존회원");
        var sameEmail = TestAccounts.signUpAndLogin(mvc, email(label), "다른회원");
        var same = requestLink(label);
        expectConnectDenied(same.session(), same.ticket(), target);
        String manual = requestDifferentEmailLink(local, "manual-purpose");
        var signup = requestSignup("signup-purpose");
        mvc.perform(asSettings(local, confirmLink(same.ticket(), PASSWORD))).andExpect(status().isConflict());
        mvc.perform(asSettings(local, confirmLink(signup.ticket(), PASSWORD))).andExpect(status().isConflict());
        expectConnectDenied(signup.session(), manual, target);
        expectExpiredTicket(same.session(), manual);
        mvc.perform(confirm(manual, PASSWORD, true).session(local)).andExpect(status().isConflict());
        mvc.perform(connect(signup.ticket(), target, PASSWORD, true).session(local)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        assertUnlinked(local);
        assertUnlinked(sameEmail);
    }

    @ParameterizedTest
    @ValueSource(strings = {"email", "subject", "member"})
    void bothPathsRecheckGoogleEmailSubjectAndLocalMembershipAtConfirmation(String claimed) throws Exception {
        String label = "claim-" + claimed;
        String target = localEmail(label);
        var local = TestAccounts.signUpAndLogin(mvc, target, "기존회원");
        var pending = requestSignup(label);
        String manual = requestDifferentEmailLink(local, label);
        if (claimed.equals("email")) {
            var owner = TestAccounts.signUpAndLogin(mvc, email(label), "다른회원");
            assertUnlinked(owner);
        } else {
            boolean sameMember = claimed.equals("member");
            String ownerEmail = sameMember ? target : localEmail("claim-owner");
            var owner = sameMember ? loginWithPassword(target) : TestAccounts.signUpAndLogin(mvc, ownerEmail, "다른회원");
            String subject = sameMember ? "already-linked" : label;
            String proof = signed(subject, ownerEmail, issue("link", owner).nonce(), time.trusted);
            mvc.perform(asSettings(owner, link(proof))).andExpect(status().isNoContent());
        }
        long before = users.count();
        var denied = mvc.perform(connect(pending.ticket(), target, PASSWORD, true).session(pending.session()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GOOGLE_LINK_CONFLICT")).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(pending.session());
        mvc.perform(asSettings(local, confirmLink(manual, PASSWORD))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GOOGLE_LINK_CONFLICT"));
        assertThat(users.count()).isEqualTo(before);
        if (claimed.equals("member")) {
            var login = issue("login", null);
            String original = signed("already-linked", target, login.nonce(), time.trusted);
            mvc.perform(submit(original, false).session(login.session())).andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(local.getAttribute(LoginSession.USER_ID)));
        } else {
            assertUnlinked(local);
        }
        if (claimed.equals("subject")) {
            String proof = verified(label, issue("link", local).nonce());
            mvc.perform(asSettings(local, link(proof))).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("GOOGLE_LINK_CONFLICT"))
                    .andExpect(jsonPath("$.linkTicket").doesNotExist());
            assertUnlinked(local);
        }
    }

    @Test
    void wrongPasswordDoesNotLinkAndSameTicketCanBeRetriedBeforeFiveMinutes() throws Exception {
        String label = "retry";
        var local = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        Object id = local.getAttribute(LoginSession.USER_ID);
        PendingLink pending = requestLink(label);
        assertUnlinked(local);
        var denied = mvc.perform(confirm(pending.ticket(), "wrong-password", true).session(pending.session()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GOOGLE_PASSWORD_INVALID")).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(pending.session());
        assertUnlinked(local);

        time.advance(Duration.ofMinutes(5).minusSeconds(1));
        var retry = mvc.perform(confirm(pending.ticket(), PASSWORD, true).session(pending.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andReturn();
        Cookie remembered = retry.getResponse().getCookie(COOKIE);
        assertThat(remembered).isNotNull();
        assertThat(remembered.isHttpOnly()).isTrue();
        assertThat(remembered.getMaxAge()).isPositive();
        mvc.perform(get(ME).cookie(remembered)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
    }

    @Test
    void confirmationSharesThePasswordAttemptLimitWithLocalLogin() throws Exception {
        String label = "ticket-limit";
        var local = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        PendingLink pending = requestLink(label);
        for (int attempt = 0; attempt < LoginAttemptLimiter.EMAIL_LIMIT; attempt++) {
            mvc.perform(confirm(pending.ticket(), "wrong-password", false).session(pending.session()))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("GOOGLE_PASSWORD_INVALID"));
        }
        mvc.perform(confirm(pending.ticket(), PASSWORD, false).session(pending.session()))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email(label), PASSWORD)))
                .andExpect(status().isTooManyRequests());
        assertAnonymous(pending.session());
        assertUnlinked(local);
    }

    @Test
    void confirmationTicketExpiresAtFiveMinutes() throws Exception {
        String label = "ticket-expiry";
        var local = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        PendingLink pending = requestLink(label);
        time.advance(Duration.ofMinutes(5));
        expectExpiredTicket(pending.session(), pending.ticket());
        assertUnlinked(local);
    }

    @Test
    void confirmationRequiresBothTheIssuingSessionAndTheExactTicket() throws Exception {
        String label = "ticket-binding";
        var local = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        PendingLink pending = requestLink(label);
        expectExpiredTicket(new MockHttpSession(), pending.ticket());
        String ticket = pending.ticket();
        String altered = tampered(ticket);
        expectExpiredTicket(pending.session(), altered);
        assertUnlinked(local);
    }

    @Test
    void confirmationCannotReplaceAnExistingSessionOrRememberedAccount() throws Exception {
        String label = "ticket-owner";
        var local = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        PendingLink pending = requestLink(label);
        var login = completeSignup(requestSignup("other-owner"), true);
        var existing = (MockHttpSession) login.getRequest().getSession(false);
        Cookie remembered = login.getResponse().getCookie(COOKIE);
        assertThat(remembered).isNotNull();

        mvc.perform(confirm(pending.ticket(), PASSWORD, false).session(existing))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(confirm(pending.ticket(), PASSWORD, false).session(pending.session()).cookie(remembered))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(get(ME).session(existing)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email("other-owner")));
        mvc.perform(get(ME).cookie(remembered)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email("other-owner")));
        assertUnlinked(local);
    }

    @Test
    void untrustedSignatureForExistingEmailCannotStartConfirmation() throws Exception {
        String label = "forged-existing";
        var local = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        Challenge login = issue("login", null);
        String forged = signed(label, login.nonce(), time.unrelated);
        var denied = mvc.perform(submit(forged, true).session(login.session()))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.linkTicket").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist()).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(login.session());
        assertUnlinked(local);
    }

    @Test
    void linkedIdentityReturnsTheOriginalLocalUserIdOnFreshGoogleLogin() throws Exception {
        String label = "linked";
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        Object id = session.getAttribute(LoginSession.USER_ID);
        mvc.perform(get(BASE + "status").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(false));
        Challenge beforeLink = issue("login", null);
        mvc.perform(submit(verified(label, beforeLink.nonce()), true).session(beforeLink.session()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GOOGLE_LINK_REQUIRED"));
        assertAnonymous(beforeLink.session());
        Challenge link = issue("link", session);
        mvc.perform(asSettings(session, link(verified(label, link.nonce()))))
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
        Challenge initial = issue("login", null);
        var pending = requestSignup(label, initial.session(), verified(label, initial.nonce()), !remember);
        time.advance(Duration.ofMinutes(5).minusSeconds(1));
        var signup = completeSignup(pending, remember);
        assertSessionAndRememberMe(initial.session(), signup, email(label), remember);

        long count = users.count();
        Long id = users.findByEmail(email(label)).orElseThrow().getId();
        Challenge login = issue("login", null);
        var result = mvc.perform(submit(verified(label, login.nonce()), remember).session(login.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.email").value(email(label))).andReturn();
        assertSessionAndRememberMe(login.session(), result, email(label), remember);
        assertThat(users.count()).isEqualTo(count);
    }

    private void assertSessionAndRememberMe(MockHttpSession previous, MvcResult result, String expectedEmail, boolean remember) throws Exception {
        var loggedIn = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(loggedIn).isNotNull();
        assertThat(previous.isInvalid()).isTrue();
        assertThat(loggedIn.getId()).isNotEqualTo(previous.getId());
        mvc.perform(get(ME).session(loggedIn)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(expectedEmail));
        loggedIn.invalidate();
        Cookie cookie = result.getResponse().getCookie(COOKIE);
        if (remember) {
            assertThat(cookie).isNotNull();
            assertThat(cookie.getMaxAge()).isPositive();
            assertThat(cookie.isHttpOnly()).isTrue();
            mvc.perform(get(ME).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(expectedEmail));
        } else {
            if (cookie != null) assertThat(cookie.getMaxAge()).isZero();
            assertAnonymous(null);
        }
    }

    @Test
    void googleLoginCannotReplaceAnExistingSessionOrRememberedAccount() throws Exception {
        String label = "current-owner";
        var first = completeSignup(requestSignup(label), true);
        Cookie remembered = first.getResponse().getCookie(COOKIE);
        var existing = (MockHttpSession) first.getRequest().getSession(false);
        assertThat(remembered).isNotNull();
        mvc.perform(write("nonce", "{\"purpose\":\"login\"}").session(existing))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(write("nonce", "{\"purpose\":\"login\"}").cookie(remembered))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        Challenge pending = issue("login", null);
        var other = verified("other-account", pending.nonce());
        mvc.perform(submit(other, false).session(existing))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(submit(other, false).session(pending.session()).cookie(remembered))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        var otherSignup = requestSignup("signup-other-account");
        mvc.perform(signup(otherSignup.ticket(), false).session(existing))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(signup(otherSignup.ticket(), false).session(otherSignup.session()).cookie(remembered))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        assertThat(users.existsByEmail(email(otherSignup.label()))).isFalse();
        mvc.perform(get(ME).session(existing)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email(label)));
        mvc.perform(get(ME).cookie(remembered)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email(label)));
        assertThat(users.existsByEmail(email("other-account"))).isFalse();
    }

    @Test
    void untrustedSignatureLeavesNoUserLoginOrRememberCookie() throws Exception {
        Challenge challenge = issue("login", null);
        long before = users.count();
        String rejected = signed("rejected", challenge.nonce(), time.unrelated);
        var result = mvc.perform(submit(rejected, true).session(challenge.session()))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.signupTicket").doesNotExist()).andReturn();
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous((MockHttpSession) result.getRequest().getSession(false));
        assertThat(users.count()).isEqualTo(before);
    }

    private MockHttpSession googleOnly(String label) throws Exception {
        return (MockHttpSession) completeSignup(requestSignup(label), false).getRequest().getSession(false);
    }

    private static MockHttpServletRequestBuilder googleCheck(String credential, String nonce) {
        return post("/api/reauth").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"credential":"%s","preparedNonce":"%s"}
                        """.formatted(credential, nonce));
    }

    private void rejectedGoogleCheck(MockHttpSession session, String credential, String nonce) throws Exception {
        mvc.perform(as(session, googleCheck(credential, nonce))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REAUTH_GOOGLE")).andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void settingsGoogleProofUsesSameSessionAndLinkedSubjectWithoutMail() throws Exception {
        String label = "settings-google";
        var session = googleOnly(label);
        var sessionId = session.getId();
        long count = users.count();
        mvc.perform(as(session, get("/api/reauth"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.googleClientId").value(CLIENT)).andExpect(jsonPath("$.mailAvailable").value(false));
        mvc.perform(as(session, get("/api/settings"))).andExpect(status().isForbidden());

        var one = issue("reauth", session).nonce();
        var two = issue("reauth", session).nonce();
        String token = signed(label, email("changed-google-email"), one, time.trusted);
        var result = mvc.perform(as(session, googleCheck(token, one))).andExpect(status().isOk())
                .andExpect(jsonPath("$.ttlMs").value(600000)).andReturn();
        String proof = JsonPath.read(result.getResponse().getContentAsString(), "$.token");
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        assertThat(session.getId()).isEqualTo(sessionId);
        assertThat(users.count()).isEqualTo(count);
        mvc.perform(as(session, get("/api/settings")).header("X-Settings-Proof", proof))
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.email").value(email(label)));
        rejectedGoogleCheck(session, token, one);
        mvc.perform(as(session, googleCheck(verified(label, two), two))).andExpect(status().isOk());
        time.advance(Duration.ofMinutes(10));
        mvc.perform(as(session, get("/api/settings")).header("X-Settings-Proof", proof)).andExpect(status().isForbidden());
    }

    @Test
    void settingsGoogleProofRejectsWrongSubjectSignatureNonceAndExpiredChallenge() throws Exception {
        String label = "settings-sub";
        var session = googleOnly(label);
        var first = issue("reauth", session).nonce();
        rejectedGoogleCheck(session, signed("unlinked", email(label), first, time.trusted), first);
        var second = issue("reauth", session).nonce();
        rejectedGoogleCheck(session, signed(label, second, time.unrelated), second);
        var third = issue("reauth", session).nonce();
        rejectedGoogleCheck(session, verified(label, issue("link", session).nonce()), third);
        var expired = issue("reauth", session).nonce();
        time.advance(Duration.ofMinutes(5));
        rejectedGoogleCheck(session, verified(label, expired), expired);
        mvc.perform(as(session, get("/api/settings"))).andExpect(status().isForbidden());
        mvc.perform(get(ME).session(session)).andExpect(jsonPath("$.email").value(email(label)));
    }

    @Test
    void settingsGoogleProofRejectsOtherSessionMissingHeadersAndUnlinkedMembers() throws Exception {
        String label = "settings-session";
        var session = googleOnly(label);
        String body = "{\"purpose\":\"reauth\"}";
        mvc.perform(write("nonce", body)).andExpect(status().isUnauthorized());
        mvc.perform(write("nonce", body).session(session)).andExpect(status().isConflict());
        mvc.perform(write("nonce", body).session(session).header(PAGE_USER, "-1")).andExpect(status().isConflict());
        var local = TestAccounts.signUpAndLogin(mvc, email("settings-unlinked"), "회원");
        mvc.perform(as(local, get("/api/reauth"))).andExpect(jsonPath("$.googleClientId").isEmpty());
        mvc.perform(as(local, write("nonce", body))).andExpect(status().isForbidden());

        var login = issue("login", null);
        var second = (MockHttpSession) mvc.perform(submit(verified(label, login.nonce()), false).session(login.session()))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
        var one = issue("reauth", session).nonce();
        var credential = verified(label, one);
        rejectedGoogleCheck(second, credential, one);
        mvc.perform(googleCheck(credential, one).session(session)).andExpect(status().isConflict());
        mvc.perform(as(session, googleCheck(credential, one))).andExpect(status().isOk());
    }

    @Test
    void settingsGoogleProofDoesNotSurvivePasswordChangeInTheSameSession() throws Exception {
        String label = "settings-version";
        var session = TestAccounts.signUpAndLogin(mvc, email(label), "회원");
        mvc.perform(asSettings(session, link(verified(label, issue("link", session).nonce()))))
                .andExpect(status().isNoContent());
        var old = issue("reauth", session).nonce();
        mvc.perform(asSettings(session, put("/api/settings/password")).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"%s","newPassword":"new-planner-password-123"}
                                """.formatted(PASSWORD)))
                .andExpect(status().isNoContent());
        rejectedGoogleCheck(session, verified(label, old), old);
        var next = issue("reauth", session).nonce();
        mvc.perform(as(session, googleCheck(verified(label, next), next))).andExpect(status().isOk());
    }

    @Test
    void settingsGoogleProofSharesFailureLimitWithOtherMethods() throws Exception {
        var session = googleOnly("settings-limit");
        for (int i = 0; i < 4; i++) {
            var nonce = issue("reauth", session).nonce();
            rejectedGoogleCheck(session, verified("another-google", nonce), nonce);
        }
        mvc.perform(as(session, post("/api/reauth")).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"wrong\"}"))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("REAUTH_LIMIT"));
        var last = issue("reauth", session).nonce();
        mvc.perform(as(session, googleCheck(verified("settings-limit", last), last))).andExpect(status().isTooManyRequests());
    }

    private record PairUsers(String label, MockHttpSession google, MockHttpSession local) {
        String alternateEmail() { return email(label + "-local"); }
    }

    private PairUsers existingUsers(String label) throws Exception {
        var google = completeSignup(requestSignup(label), false);
        var local = TestAccounts.signUpAndLogin(mvc, email(label + "-local"), "기존회원");
        var session = (MockHttpSession) google.getRequest().getSession(false);
        reauthGoogle(session, email(label));
        return new PairUsers(label, session, local);
    }

    private void reauthGoogle(MockHttpSession session, String address) throws Exception {
        when(mailer.hasSmtpSender()).thenReturn(true);
        mvc.perform(as(session, post("/api/reauth/email").header(HEADER, "fetch")))
                .andExpect(status().isNoContent());
        var code = ArgumentCaptor.forClass(String.class);
        verify(mailer, atLeastOnce()).sendSettingsReauth(eq(address), code.capture());
        googleProofs.put(session, TestAccounts.settingsHeaders(mvc, session, Map.of("code", code.getValue())));
    }

    private MockHttpServletRequestBuilder asSettings(MockHttpSession session, MockHttpServletRequestBuilder request)
            throws Exception {
        var headers = googleProofs.get(session);
        return request.session(session).headers(headers != null ? headers : TestAccounts.settingsHeaders(mvc, session));
    }

    private static MockHttpServletRequestBuilder as(MockHttpSession session, MockHttpServletRequestBuilder request) {
        return request.session(session).header(PAGE_USER, session.getAttribute(LoginSession.USER_ID));
    }

    private static MockHttpServletRequestBuilder pair(String credential, String email, String password) {
        return write("pair", """
                {"credential":"%s","email":"%s","password":"%s","rememberMe":true}
                """.formatted(credential, email, password));
    }

    private String pairCredential(MockHttpSession session, String label) throws Exception {
        return verified(label, issue("pair", session).nonce());
    }

    private MockHttpSession createPair(PairUsers accounts, MockHttpSession current) throws Exception {
        Object id = accounts.local().getAttribute(LoginSession.USER_ID);
        var request = pair(pairCredential(current, accounts.label()), accounts.alternateEmail(), PASSWORD);
        var result = mvc.perform(asSettings(current, request)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.email").value(accounts.alternateEmail())).andReturn();
        var next = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(current.isInvalid()).isTrue();
        assertThat(next.getId()).isNotEqualTo(current.getId());
        mvc.perform(get(ME).session(next)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        return next;
    }

    private long assertPair(MockHttpSession session, String role, String otherEmail) throws Exception {
        var result = mvc.perform(as(session, get(BASE + "pair"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(true)).andExpect(jsonPath("$.role").value(role))
                .andExpect(jsonPath("$.otherEmail").value(otherEmail)).andExpect(jsonPath("$.pairId").isNumber()).andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.pairId");
        return id.longValue();
    }

    private static MockHttpServletRequestBuilder unpair(long id) {
        return write("unpair", "{\"pairId\":" + id + "}");
    }

    private record PendingChoice(MockHttpSession session, String ticket) {}

    private PendingChoice requestChoice(PairUsers accounts) throws Exception {
        var login = issue("login", null);
        var result = mvc.perform(submit(verified(accounts.label(), login.nonce()), true).session(login.session()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GOOGLE_ACCOUNT_CHOICE"))
                .andExpect(jsonPath("$.email").value(email(accounts.label())))
                .andExpect(jsonPath("$.alternateEmail").value(accounts.alternateEmail()))
                .andExpect(jsonPath("$.choiceTicket").isNotEmpty()).andReturn();
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(login.session());
        return new PendingChoice(login.session(), JsonPath.read(result.getResponse().getContentAsString(), "$.choiceTicket"));
    }

    private static MockHttpServletRequestBuilder choose(String ticket, String account, boolean remember) {
        return write("choose", """
                {"choiceTicket":"%s","account":"%s","rememberMe":%s}
                """.formatted(ticket, account, remember));
    }

    private void assertChoiceDenied(MockHttpSession session, String ticket) throws Exception {
        var result = mvc.perform(choose(ticket, "alternate", true).session(session)).andExpect(status().isConflict()).andReturn();
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(session);
    }

    private MvcResult chooseAccount(PairUsers accounts, String role, Object id, boolean remember) throws Exception {
        var pending = requestChoice(accounts);
        var result = mvc.perform(choose(pending.ticket(), role, remember).session(pending.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andReturn();
        assertThat(pending.session().isInvalid()).isTrue();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        mvc.perform(get(ME).session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        assertChoiceDenied(new MockHttpSession(), pending.ticket());
        return result;
    }

    @Test
    void pairingKeepsBothUserIdsAndPrivateCalendarsSeparateAndUnpairRevokesAlternateAccess() throws Exception {
        var accounts = existingUsers("pair-calendars");
        var stranger = TestAccounts.signUpAndLogin(mvc, email("pair-unrelated"), "다른회원");
        Object googleId = accounts.google().getAttribute(LoginSession.USER_ID);
        Object localId = accounts.local().getAttribute(LoginSession.USER_ID);
        assertThat(googleId).isNotEqualTo(localId);
        long count = users.count();
        mvc.perform(post("/api/schedules").session(accounts.local()).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"date":"2030-01-15","startTime":"09:00","title":"나만 보는 일정","privateToMe":true}
                                """))
                .andExpect(status().isCreated());

        var switched = createPair(accounts, accounts.google());
        long pairId = assertPair(switched, "alternate", email(accounts.label()));
        time.advance(Duration.ofMinutes(1));
        var primary = chooseAccount(accounts, "primary", googleId, false);
        assertThat(primary.getResponse().getCookie(COOKIE)).isNull();
        var google = (MockHttpSession) primary.getRequest().getSession(false);
        reauthGoogle(google, email(accounts.label()));
        assertThat(assertPair(google, "primary", accounts.alternateEmail())).isEqualTo(pairId);
        mvc.perform(get("/api/calendar").session(google).param("month", "2030-01"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.schedules.length()").value(0));
        var alternate = chooseAccount(accounts, "alternate", localId, true);
        var local = (MockHttpSession) alternate.getRequest().getSession(false);
        var cookie = alternate.getResponse().getCookie(COOKIE);
        assertThat(cookie).isNotNull();
        mvc.perform(get(ME).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(localId));
        mvc.perform(get("/api/calendar").session(local).param("month", "2030-01"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.schedules.length()").value(1))
                .andExpect(jsonPath("$.schedules[0].title").value("나만 보는 일정"));

        mvc.perform(asSettings(stranger, unpair(pairId))).andExpect(status().isConflict());
        assertThat(assertPair(google, "primary", accounts.alternateEmail())).isEqualTo(pairId);
        var stale = requestChoice(accounts);
        mvc.perform(asSettings(google, unpair(pairId + 1))).andExpect(status().isConflict());
        mvc.perform(asSettings(google, unpair(pairId))).andExpect(status().isNoContent());
        mvc.perform(as(google, get(BASE + "pair"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(false)).andExpect(jsonPath("$.otherEmail").doesNotExist());
        assertChoiceDenied(stale.session(), stale.ticket());
        assertAnonymous(accounts.local());
        assertAnonymous(switched);
        assertAnonymous(local);
        mvc.perform(get(ME).cookie(cookie)).andExpect(status().isUnauthorized());
        var login = issue("login", null);
        mvc.perform(submit(verified(accounts.label(), login.nonce()), false).session(login.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(googleId));
        assertThat(users.count()).isEqualTo(count);
    }

    @Test
    void pairingRequiresLoginAndMatchingPageAccountForEveryOperation() throws Exception {
        var local = TestAccounts.signUpAndLogin(mvc, email("pair-headers"), "기존회원");
        for (var request : new MockHttpServletRequestBuilder[]{write("nonce", "{\"purpose\":\"pair\"}"),
                get(BASE + "pair"), pair("unverified", email("pair-headers"), PASSWORD), unpair(1)}) {
            mvc.perform(request).andExpect(status().isUnauthorized());
            mvc.perform(request.session(local)).andExpect(status().isConflict());
            mvc.perform(request.header(PAGE_USER, -1)).andExpect(status().isConflict());
        }
    }

    @Test
    void localMemberCanPairButCannotReuseOrTransferTheChoice() throws Exception {
        var accounts = existingUsers("pair-choice");
        var local = createPair(accounts, accounts.local());
        var duplicate = pair(pairCredential(local, accounts.label()), accounts.alternateEmail(), PASSWORD);
        mvc.perform(asSettings(local, duplicate)).andExpect(status().isConflict());
        var pending = requestChoice(accounts);
        assertChoiceDenied(new MockHttpSession(), pending.ticket());
        String ticket = pending.ticket();
        assertChoiceDenied(pending.session(), tampered(ticket));
        var expired = requestChoice(accounts);
        time.advance(Duration.ofMinutes(5));
        assertChoiceDenied(expired.session(), expired.ticket());
        var wrongPurpose = requestChoice(accounts);
        expectExpiredTicket(wrongPurpose.session(), wrongPurpose.ticket());
        var invalid = requestChoice(accounts);
        mvc.perform(choose(invalid.ticket(), "unknown", true).session(invalid.session())).andExpect(status().isConflict());
        assertAnonymous(invalid.session());
        long pairId = assertPair(local, "alternate", email(accounts.label()));
        mvc.perform(asSettings(local, unpair(pairId))).andExpect(status().isNoContent());
        assertAnonymous(local);
    }

    @Test
    void pairRequiresTwoExistingDistinctMembersAndOneOfTheirSessions() throws Exception {
        var accounts = existingUsers("pair-members");
        var third = TestAccounts.signUpAndLogin(mvc, email("pair-third"), "제삼자");
        var google = accounts.google();
        var local = accounts.local();
        long count = users.count();
        mvc.perform(asSettings(google, pair(pairCredential(google, accounts.label()), email("pair-missing"), PASSWORD)))
                .andExpect(status().isUnauthorized());
        mvc.perform(asSettings(local, pair(pairCredential(local, "pair-unregistered"), accounts.alternateEmail(), PASSWORD)))
                .andExpect(status().isConflict());
        mvc.perform(asSettings(third, pair(pairCredential(third, accounts.label()), accounts.alternateEmail(), PASSWORD)))
                .andExpect(status().isConflict());
        var linkChallenge = issue("link", third);
        mvc.perform(asSettings(third, link(verified("pair-third", linkChallenge.nonce())))).andExpect(status().isNoContent());
        mvc.perform(asSettings(third, pair(pairCredential(third, "pair-third"), email("pair-third"), PASSWORD)))
                .andExpect(status().isConflict());
        for (var session : new MockHttpSession[]{google, local, third}) {
            mvc.perform(as(session, get(BASE + "pair"))).andExpect(status().isOk()).andExpect(jsonPath("$.linked").value(false));
        }
        assertThat(users.count()).isEqualTo(count);
    }

    @Test
    void passwordAttemptsAreSharedByPairingAndEmailLogin() throws Exception {
        var accounts = existingUsers("pair-limit");
        var google = accounts.google();
        for (int i = 0; i < LoginAttemptLimiter.EMAIL_LIMIT; i++) {
            mvc.perform(asSettings(google, pair(pairCredential(google, accounts.label()), accounts.alternateEmail(), "wrong-password")))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("GOOGLE_PASSWORD_INVALID"));
        }
        mvc.perform(asSettings(google, pair(pairCredential(google, accounts.label()), accounts.alternateEmail(), PASSWORD)))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(accounts.alternateEmail(), PASSWORD)))
                .andExpect(status().isTooManyRequests());
        mvc.perform(as(google, get(BASE + "pair"))).andExpect(status().isOk()).andExpect(jsonPath("$.linked").value(false));
    }

    @Test
    void stalePairTabDoesNotInvalidateTheLatestGoogleConfirmation() throws Exception {
        var accounts = existingUsers("pair-two-tabs");
        var current = accounts.google();
        String stale = pairCredential(current, accounts.label());
        String latest = pairCredential(current, accounts.label());
        mvc.perform(asSettings(current, pair(stale, accounts.alternateEmail(), PASSWORD)))
                .andExpect(status().isUnauthorized());
        mvc.perform(as(current, get(BASE + "pair"))).andExpect(status().isOk()).andExpect(jsonPath("$.linked").value(false));
        var result = mvc.perform(asSettings(current, pair(latest, accounts.alternateEmail(), PASSWORD)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(accounts.local().getAttribute(LoginSession.USER_ID)))
                .andReturn();
        assertPair((MockHttpSession) result.getRequest().getSession(false), "alternate", email(accounts.label()));
    }

    @Test
    void pairProofMustBeTrustedSingleUseAndBoundToItsPurposeAndSession() throws Exception {
        var accounts = existingUsers("pair-proof");
        var google = accounts.google();
        String label = accounts.label();
        String target = accounts.alternateEmail();
        String wrongKey = signed(label, issue("pair", google).nonce(), time.unrelated);
        mvc.perform(asSettings(google, pair(wrongKey, target, PASSWORD))).andExpect(status().isUnauthorized());
        String credential = pairCredential(google, label);
        var denied = mvc.perform(asSettings(google, pair(credential, target, "wrong-password")))
                .andExpect(status().isUnauthorized()).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
        mvc.perform(asSettings(google, pair(credential, target, PASSWORD))).andExpect(status().isUnauthorized());
        String otherSession = pairCredential(accounts.local(), label);
        issue("pair", google);
        mvc.perform(asSettings(google, pair(otherSession, target, PASSWORD))).andExpect(status().isUnauthorized());
        var forLink = verified(label, issue("link", google).nonce());
        mvc.perform(asSettings(google, pair(forLink, target, PASSWORD))).andExpect(status().isUnauthorized());
        mvc.perform(asSettings(google, link(pairCredential(google, label)))).andExpect(status().isUnauthorized());
        String expired = pairCredential(google, label);
        time.advance(Duration.ofMinutes(5));
        mvc.perform(asSettings(google, pair(expired, target, PASSWORD))).andExpect(status().isUnauthorized());
        mvc.perform(as(google, get(BASE + "pair"))).andExpect(status().isOk()).andExpect(jsonPath("$.linked").value(false));
        mvc.perform(get(ME).session(google)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email(label)));
    }

    private String prepareTab(MockHttpSession session) throws Exception {
        var response = mvc.perform(write("nonce", "{\"purpose\":\"login\",\"prepare\":true}").session(session))
                .andExpect(status().isOk()).andReturn().getResponse();
        return JsonPath.read(response.getContentAsString(), "$.nonce");
    }

    private MockHttpServletRequestBuilder selectTab(MockHttpSession session, String nonce, String credential) {
        return write("login", "{\"credential\":\"" + credential + "\",\"preparedNonce\":\"" + nonce
                + "\",\"rememberMe\":false}").session(session);
    }

    @Test
    void preparingAnotherTabDoesNotConsumeTheFirstButtonOrPendingSignup() throws Exception {
        var session = new MockHttpSession();
        String a = prepareTab(session);
        String b = prepareTab(session);
        assertThat(a).isNotEqualTo(b);
        String proof = verified("prepared-tabs", a);
        mvc.perform(selectTab(new MockHttpSession(), a, proof)).andExpect(status().isUnauthorized());
        var response = mvc.perform(selectTab(session, a, proof)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GOOGLE_SIGNUP_REQUIRED")).andReturn().getResponse();
        String ticket = JsonPath.read(response.getContentAsString(), "$.signupTicket");
        prepareTab(session);
        assertThat(nonces.pending(session, ticket)).isNotNull();
        mvc.perform(selectTab(session, a, proof)).andExpect(status().isUnauthorized());
        mvc.perform(selectTab(session, b, proof)).andExpect(status().isUnauthorized());
        assertAnonymous(session);
    }

    @Test
    void preparedButtonsAreBoundedAndExpireAtFiveMinutes() throws Exception {
        var session = new MockHttpSession();
        String first = prepareTab(session);
        for (int i = 0; i < 8; i++) prepareTab(session);
        mvc.perform(selectTab(session, first, verified("evicted", first))).andExpect(status().isUnauthorized());
        String last = prepareTab(session);
        time.advance(Duration.ofMinutes(5));
        mvc.perform(selectTab(session, last, verified("expired-button", last))).andExpect(status().isUnauthorized());
        assertAnonymous(session);
    }
}
