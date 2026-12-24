package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;

import com.jayway.jsonpath.JsonPath;
import com.planner.account.AccountDeletionService;
import com.planner.common.RuleException;
import com.planner.config.TimeConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = "NAVER_LOGIN_PUBLIC=false")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE, printOnlyOnFailure = false)
@AutoConfigureTestDatabase
class SocialAuthApiTests {
    private static final String BASE = "/api/auth/social/";
    private static final String HOST = "pentask.duckdns.org";
    private static final String ORIGIN = "https://" + HOST;
    private static final String REQUEST = "{\"provider\":\"naver\",\"rememberMe\":true}";
    private static final String SUBJECT = "test-subject";
    private static final String REMEMBER = "PLANNER_REMEMBER";

    @TestConfiguration(proxyBeanMethods = false)
    static class Time {
        private volatile Instant now = Instant.parse("2030-01-01T00:00:00Z");
        @Bean @Primary Clock socialClock() { return ((InstantSource) () -> now).withZone(TimeConfig.ZONE); }
        void advance(Duration duration) { now = now.plus(duration); }
    }

    @Autowired MockMvc mvc;
    @Autowired AuthService auth;
    @Autowired AccountDeletionService deletions;
    @Autowired Time time;
    @MockitoBean SocialProviderClient provider;
    @MockitoBean SocialEnrollmentService enrollment;
    @MockitoBean SocialAccountService accounts;

    @BeforeEach void configured() {
        time.advance(Duration.ofMinutes(2));
        when(provider.enabled("naver")).thenReturn(true);
        when(provider.enabled("kakao")).thenReturn(true);
        when(enrollment.enabled()).thenReturn(true);
    }

    private MockHttpServletRequestBuilder onSite(MockHttpServletRequestBuilder request) {
        return request.secure(true).with(req -> {
            req.setServerName(HOST);
            req.setServerPort(443);
            return req;
        });
    }

    private MockHttpServletRequestBuilder submit(String path, String body) {
        return onSite(post(BASE + path)).header(HEADER, "fetch").header("Origin", ORIGIN)
                .contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private record Flow(MockHttpSession session, String name, String state, String verifier) {
        @Override public String toString() { return name; }
    }

    private Flow start(String name) throws Exception {
        String redirect = ORIGIN + "/oauth/" + name;
        String[] proof = new String[2];
        when(provider.authorize(eq(name), eq(redirect), anyString(), anyString())).thenAnswer(call -> {
            proof[0] = call.getArgument(2);
            proof[1] = call.getArgument(3);
            return "https://example.invalid/authorize?state=" + proof[0];
        });
        var result = mvc.perform(submit("start", "{\"provider\":\"" + name + "\",\"rememberMe\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.url").isNotEmpty()).andReturn();
        assertThat(proof[0]).isNotBlank();
        assertThat(proof[1]).hasSize(43).isNotEqualTo(proof[0]);
        assertThat(result.getResponse().getContentAsString()).doesNotContain(proof[1]);
        var session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session.getAttribute(LoginSession.USER_ID)).isNull();
        when(provider.exchange(name, redirect, proof[0], proof[1], "fixture-code")).thenReturn(SUBJECT);
        return new Flow(session, name, proof[0], proof[1]);
    }

    private MockHttpServletRequestBuilder callback(Flow flow) {
        return submit("callback", """
                {"provider":"%s","code":"fixture-code","state":"%s"}
                """.formatted(flow.name, flow.state)).session(flow.session);
    }

    @Test void onlyShowsConfiguredMethodsAndDoesNotCreateASessionForConfig() throws Exception {
        var config = mvc.perform(onSite(get(BASE + "config"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.naver").value(true)).andExpect(jsonPath("$.kakao").value(true))
                .andExpect(jsonPath("$.naverReviewOnly").value(true)).andReturn();
        assertThat(config.getRequest().getSession(false)).isNull();
        when(provider.enabled("naver")).thenReturn(false);
        mvc.perform(onSite(get(BASE + "config"))).andExpect(jsonPath("$.naver").value(false))
                .andExpect(jsonPath("$.kakao").value(true));
        mvc.perform(submit("start", REQUEST)).andExpect(status().isNotFound());
        when(enrollment.enabled()).thenReturn(false);
        mvc.perform(onSite(get(BASE + "config"))).andExpect(jsonPath("$.kakao").value(false));
    }

    @ParameterizedTest @ValueSource(strings = {"naver", "kakao"})
    void callbackPageDoesNotCacheLeakOrRedeemTheCodeOnGet(String name) throws Exception {
        var result = mvc.perform(onSite(get("/oauth/" + name).param("code", "fixture-code").param("state", "state")))
                .andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Cache-Control", "no-store")).andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
        verify(provider, never()).exchange(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test void rejectsInsecureOrWrongHostAndMissingCsrfHeaderBeforeIssuingState() throws Exception {
        mvc.perform(submit("start", REQUEST).secure(false)).andExpect(status().isNotFound());
        mvc.perform(submit("start", REQUEST).with(req -> {
            req.setServerName("example.invalid");
            return req;
        })).andExpect(status().isNotFound());
        mvc.perform(onSite(post(BASE + "start")).contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isForbidden());
        mvc.perform(submit("start", REQUEST).header("X-Planner-User", "123"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        verify(provider, never()).authorize(anyString(), anyString(), anyString(), anyString());
    }

    @Test void loginStartLimitIsTemporaryAndAppliesBeforeSessionCreation() throws Exception {
        when(provider.authorize(eq("naver"), eq(ORIGIN + "/oauth/naver"), anyString(), anyString()))
                .thenReturn("https://example.invalid/authorize");
        for (int i = 0; i < 60; i++) mvc.perform(submit("start", REQUEST)).andExpect(status().isOk());
        var blocked = mvc.perform(submit("start", REQUEST)).andExpect(status().isTooManyRequests()).andReturn();
        assertThat(blocked.getRequest().getSession(false)).isNull();
        time.advance(Duration.ofMinutes(1));
        mvc.perform(submit("start", REQUEST)).andExpect(status().isOk());
    }

    @ParameterizedTest @ValueSource(strings = {"naver", "kakao"})
    void linkedOwnerGetsAFreshSessionAndRememberedDevice(String name) throws Exception {
        var user = auth.createUser("linked-" + name + "@example.com", PASSWORD, "연동");
        when(accounts.findOwner(name, SUBJECT)).thenReturn(user);
        Flow flow = start(name);
        var result = mvc.perform(callback(flow)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.getId())).andReturn();
        var signedIn = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(signedIn.getId()).isNotEqualTo(flow.session.getId());
        assertThat(result.getResponse().getCookie(REMEMBER)).isNotNull();
        mvc.perform(get("/api/auth/me").session(signedIn)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.getId()));
        mvc.perform(submit("start", REQUEST).session(signedIn)).andExpect(status().isConflict());
    }

    @Test void stateIsBoundToProviderSessionAndLifetimeBeforeAnyTokenExchange() throws Exception {
        Flow flow = start("naver");
        mvc.perform(callback(flow).session(new MockHttpSession())).andExpect(status().isBadRequest());
        mvc.perform(callback(new Flow(flow.session, "kakao", flow.state, flow.verifier))).andExpect(status().isBadRequest());
        Flow next = start("naver");
        assertThat(next.state).isNotEqualTo(flow.state);
        assertThat(next.verifier).isNotEqualTo(flow.verifier);
        mvc.perform(callback(new Flow(next.session, next.name, flow.state, next.verifier))).andExpect(status().isBadRequest());
        Flow expired = start("kakao");
        time.advance(Duration.ofMinutes(10));
        mvc.perform(callback(expired)).andExpect(status().isBadRequest());
        verify(provider, never()).exchange(anyString(), anyString(), anyString(), anyString(), anyString());
        verifyNoInteractions(accounts);
    }

    @Test void otherTabAndProviderFailureCannotCreateASessionOrReuseTheCode() throws Exception {
        Flow blocked = start("kakao");
        mvc.perform(callback(blocked).header("X-Planner-User", "42")).andExpect(status().isConflict());
        verify(provider, never()).exchange(anyString(), anyString(), anyString(), anyString(), anyString());
        Flow flow = start("naver");
        when(provider.exchange(flow.name, ORIGIN + "/oauth/naver", flow.state, flow.verifier, "fixture-code"))
                .thenThrow(new RuleException(HttpStatus.SERVICE_UNAVAILABLE, "일시적 오류"));
        mvc.perform(callback(flow)).andExpect(status().isServiceUnavailable());
        mvc.perform(callback(flow)).andExpect(status().isBadRequest());
        verify(provider).exchange(flow.name, ORIGIN + "/oauth/naver", flow.state, flow.verifier, "fixture-code");
        verifyNoInteractions(accounts);
        assertThat(flow.session.getAttribute(LoginSession.USER_ID)).isNull();
    }

    @Test void aNewLoginStartedDuringTokenExchangeSupersedesTheEarlierAttempt() throws Exception {
        Flow first = start("kakao");
        when(provider.authorize(eq("naver"), eq(ORIGIN + "/oauth/naver"), anyString(), anyString()))
                .thenReturn("https://example.invalid/authorize");
        when(provider.exchange(first.name, ORIGIN + "/oauth/kakao", first.state, first.verifier, "fixture-code"))
                .thenAnswer(call -> {
                    mvc.perform(submit("start", REQUEST).session(first.session)).andExpect(status().isOk());
                    return SUBJECT;
                });
        mvc.perform(callback(first)).andExpect(status().isBadRequest());
        assertThat(first.session.getAttribute(LoginSession.USER_ID)).isNull();
        verifyNoInteractions(accounts);
    }

    private String offer(Flow flow) throws Exception {
        var response = mvc.perform(callback(flow)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SOCIAL_ENROLL")).andExpect(jsonPath("$.provider").value(flow.name))
                .andExpect(jsonPath("$.ticket").isNotEmpty()).andExpect(jsonPath("$.subject").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist()).andReturn().getResponse();
        assertThat(response.getCookie(REMEMBER)).isNull();
        assertThat(flow.session.getAttribute(LoginSession.USER_ID)).isNull();
        return JsonPath.read(response.getContentAsString(), "$.ticket");
    }

    @Test void firstLoginRequiresTheSameSessionAndExplicitEmailVerification() throws Exception {
        Flow flow = start("kakao");
        String ticket = offer(flow);
        String email = "new-link@example.com";
        String send = "{\"ticket\":\"" + ticket + "\",\"email\":\"" + email + "\"}";
        String confirm = """
                {"ticket":"%s","email":"%s","code":"123456"}
                """.formatted(ticket, email);
        mvc.perform(submit("send", send).session(new MockHttpSession())).andExpect(status().isBadRequest());
        mvc.perform(submit("confirm", confirm.replace(ticket, "invalid")).session(flow.session))
                .andExpect(status().isBadRequest());
        verify(enrollment, never()).confirm(anyString(), anyString(), anyString(), anyString(), anyString());
        mvc.perform(submit("send", send).session(flow.session)).andExpect(status().isOk());
        verify(enrollment).send(eq(flow.name), eq(SUBJECT), eq(email), anyString(), eq(ticket));
        var user = auth.createUser(email, PASSWORD, "인증");
        when(enrollment.confirm(flow.name, SUBJECT, email, "123456", ticket)).thenReturn(user);
        var result = mvc.perform(submit("confirm", confirm).session(flow.session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(user.getId())).andReturn();
        assertThat(result.getRequest().getSession(false).getAttribute(LoginSession.USER_ID)).isEqualTo(user.getId());
        assertThat(result.getResponse().getCookie(REMEMBER)).isNotNull();
    }

    @Test void anExpiredTicketCannotSendMailOrConfirmOwnership() throws Exception {
        Flow flow = start("naver");
        String ticket = offer(flow);
        String payload = """
                {"ticket":"%s","email":"expired@example.com","code":"123456"}
                """.formatted(ticket);
        time.advance(Duration.ofMinutes(10));
        mvc.perform(submit("send", payload).session(flow.session)).andExpect(status().isBadRequest());
        mvc.perform(submit("confirm", payload).session(flow.session)).andExpect(status().isBadRequest());
        verify(enrollment, never()).send(anyString(), anyString(), anyString(), anyString(), anyString());
        verify(enrollment, never()).confirm(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test void pendingOwnerMustConfirmRecoveryBeforeReceivingASession() throws Exception {
        var user = auth.createUser("pending-social@example.com", PASSWORD, "복구");
        Flow before = start("naver");
        time.advance(Duration.ofSeconds(1));
        deletions.requestDeletion(user.getId());
        time.advance(Duration.ofSeconds(1));
        when(accounts.findOwner("naver", SUBJECT)).thenReturn(auth.findUser(user.getId()));
        mvc.perform(callback(before)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.recoveryTicket").doesNotExist());
        Flow flow = start("naver");
        var response = mvc.perform(callback(flow)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_RECOVERY_REQUIRED"))
                .andExpect(jsonPath("$.recoveryTicket").isNotEmpty()).andReturn().getResponse();
        assertThat(response.getCookie(REMEMBER)).isNull();
        assertThat(flow.session.getAttribute(LoginSession.USER_ID)).isNull();
        assertThat(auth.findUser(user.getId()).isDeletionPending()).isTrue();
        String ticket = JsonPath.read(response.getContentAsString(), "$.recoveryTicket");
        mvc.perform(post("/api/auth/recover").session(flow.session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"recoveryTicket\":\"" + ticket + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(user.getId()));
        assertThat(auth.findUser(user.getId()).isDeletionPending()).isFalse();
    }
}
