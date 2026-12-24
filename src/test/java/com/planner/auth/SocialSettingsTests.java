package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.util.Map;

import com.planner.notification.ReminderMailer;
import com.planner.support.TestAccounts;
import com.planner.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "NAVER_LOGIN_PUBLIC=true")
@AutoConfigureTestDatabase
@AutoConfigureMockMvc(print = MockMvcPrint.NONE, printOnlyOnFailure = false)
class SocialSettingsTests {
    private static final String USER = "X-Planner-User";
    private static final String UNLINK = "/api/settings/social/";
    @Autowired MockMvc mvc;
    @Autowired AuthService auth;
    @Autowired SocialEnrollmentService enrollment;
    @Autowired SocialAccountService accounts;
    @Autowired PersistentLoginService devices;
    @Autowired Clock clock;
    @MockitoBean ReminderMailer mailer;
    @MockitoBean GoogleLoginConfig google;
    @MockitoBean SocialProviderClient client;

    @BeforeEach void setup() {
        when(google.enabled()).thenReturn(true);
        when(google.clientId()).thenReturn("test-client");
        when(client.enabled("naver")).thenReturn(true);
        when(client.enabled("kakao")).thenReturn(true);
        when(mailer.hasSmtpSender()).thenReturn(true);
        when(mailer.isVerificationMailAvailable()).thenReturn(true);
    }

    private User enroll(String provider, String email) {
        String subject = "fixture-" + email;
        enrollment.send(provider, subject, email, "127.0.0.1", "fixture-ticket");
        var code = ArgumentCaptor.forClass(String.class);
        verify(mailer).sendSocialEnrollmentCode(eq(email), eq(provider), code.capture());
        return enrollment.confirm(provider, subject, email, code.getValue(), "fixture-ticket");
    }

    private MockHttpSession session(User user) {
        var req = new MockHttpServletRequest();
        SessionIssuer.start(user, false, req, new MockHttpServletResponse(), devices, clock);
        return (MockHttpSession) req.getSession(false);
    }

    private HttpHeaders verifyEmail(MockHttpSession session, User user) throws Exception {
        mvc.perform(get("/api/reauth").session(session).header(USER, user.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.emailAllowed").value(true))
                .andExpect(jsonPath("$.mailAvailable").value(true)).andExpect(jsonPath("$.googleClientId").value(""));
        mvc.perform(post("/api/reauth/email").session(session).header(HEADER, "fetch").header(USER, user.getId()))
                .andExpect(status().isNoContent());
        var code = ArgumentCaptor.forClass(String.class);
        verify(mailer).sendSettingsReauth(eq(user.getEmail()), code.capture());
        return TestAccounts.settingsHeaders(mvc, session, Map.of("code", code.getValue()));
    }

    @ParameterizedTest @ValueSource(strings = {"kakao", "naver"})
    void newSocialMemberCanOpenSettingsRenameAndRequestDeletion(String provider) throws Exception {
        var user = enroll(provider, provider + "-settings@example.org");
        var session = session(user);
        var proof = verifyEmail(session, user);
        mvc.perform(get("/api/settings").session(session).headers(proof)).andExpect(status().isOk())
                .andExpect(jsonPath("$.socialLogins.providers[0]").value(provider))
                .andExpect(jsonPath("$.socialLogins.passwordRequired").value(true));
        mvc.perform(delete(UNLINK + provider).session(session).headers(proof).header(HEADER, "fetch"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/settings/nickname").session(session).headers(proof).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content("{\"nickname\":\"새이름\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nickname").value("새이름"));
        mvc.perform(delete("/api/account").session(session).headers(proof).header(HEADER, "fetch"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING_DELETION"));
        assertThat(accounts.findOwner(provider, "fixture-" + user.getEmail()).isDeletionPending()).isTrue();
    }

    @ParameterizedTest @ValueSource(strings = {"kakao", "naver"})
    void unlinkLastRequiresPasswordProofAndRevokesAllSessions(String provider) throws Exception {
        var email = provider + "-password@example.org";
        auth.createUser(email, PASSWORD, "기존회원");
        var user = enroll(provider, email);
        var session = session(user);
        var other = session(user);
        var token = devices.replace(user, true, null, null);
        var mailProof = verifyEmail(session, user);
        var proof = TestAccounts.settingsHeaders(mvc, session);
        String url = UNLINK + provider;
        mvc.perform(delete(url).session(session).headers(mailProof).header(HEADER, "fetch"))
                .andExpect(status().isForbidden());
        mvc.perform(delete(url).session(session).header(USER, user.getId()).header(HEADER, "fetch"))
                .andExpect(status().isForbidden());
        mvc.perform(delete(url).session(session).headers(proof)).andExpect(status().isForbidden());
        mvc.perform(delete(url).session(session).header(USER, user.getId() + 1).header(HEADER, "fetch"))
                .andExpect(status().isConflict());
        assertThat(devices.valid(PersistentLoginService.hash(token))).isNotNull();
        mvc.perform(get("/api/settings").session(session).headers(proof))
                .andExpect(jsonPath("$.socialLogins.passwordRequired").value(false));
        mvc.perform(delete(url).session(session).headers(proof).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
        assertThat(devices.valid(PersistentLoginService.hash(token))).isNull();
        mvc.perform(get("/api/auth/me").session(other)).andExpect(status().isUnauthorized());
        assertThat(accounts.findOwner(provider, "fixture-" + email)).isNull();
        assertThat(auth.login(email, PASSWORD).getId()).isEqualTo(user.getId());
        assertThat(accounts.enroll(provider, "fixture-" + email, "other-" + email, accounts.recipient("other-" + email))
                .getId()).isNotEqualTo(user.getId());
    }

    @Test void twoProvidersCanDropOneByEmailWithoutLosingTheOther() throws Exception {
        var user = enroll("kakao", "both@example.org");
        accounts.enroll("naver", "second", user.getEmail(), accounts.recipient(user.getEmail()));
        var session = session(user);
        var proof = verifyEmail(session, user);
        when(client.enabled("kakao")).thenReturn(false);
        mvc.perform(delete(UNLINK + "naver").session(session).headers(proof).header(HEADER, "fetch"))
                .andExpect(status().isForbidden());
        when(client.enabled("kakao")).thenReturn(true);
        mvc.perform(delete(UNLINK + "naver").session(session).headers(proof).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        assertThat(accounts.findOwner("naver", "second")).isNull();
        assertThat(accounts.findOwner("kakao", "fixture-" + user.getEmail()).getId()).isEqualTo(user.getId());
    }
}
