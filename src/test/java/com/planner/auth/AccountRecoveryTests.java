package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.account.AccountDeletionService;
import com.planner.config.TimeConfig;
import com.planner.user.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE, printOnlyOnFailure = false)
@AutoConfigureTestDatabase
class AccountRecoveryTests {
    private static final String RECOVER = "/api/auth/recover";
    private static final String REMEMBER = "PLANNER_REMEMBER";

    @TestConfiguration(proxyBeanMethods = false)
    static class Time {
        private volatile Instant now = Instant.parse("2030-01-01T00:00:00Z");
        @Bean @Primary Clock recoveryClock() { return ((InstantSource) () -> now).withZone(TimeConfig.ZONE); }
        void advance(Duration interval) { now = now.plus(interval); }
    }

    @Autowired MockMvc mvc;
    @Autowired AuthService auth;
    @Autowired UserRepository users;
    @Autowired AccountDeletionService deletions;
    @Autowired Time time;
    @Autowired Clock clock;

    private MockHttpServletRequestBuilder login(String email, String password) {
        return post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"%s","rememberMe":true}
                        """.formatted(email, password));
    }

    private String offer(String email, MockHttpSession session) throws Exception {
        var response = mvc.perform(login(email, PASSWORD).session(session)).andExpect(status().isConflict())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("ACCOUNT_RECOVERY_REQUIRED"))
                .andExpect(jsonPath("$.email").doesNotExist()).andExpect(jsonPath("$.id").doesNotExist())
                .andExpect(jsonPath("$.recoveryTicket").isNotEmpty()).andExpect(jsonPath("$.scheduledFor").isString())
                .andReturn().getResponse();
        assertThat(response.getCookie(REMEMBER)).isNull();
        assertThat(session.getAttribute(LoginSession.USER_ID)).isNull();
        return JsonPath.read(response.getContentAsString(), "$.recoveryTicket");
    }

    private MockHttpServletRequestBuilder recover(MockHttpSession session, String ticket) {
        return post(RECOVER).session(session).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content("{\"recoveryTicket\":\"" + ticket + "\"}");
    }

    @Test
    void onlyExplicitSessionBoundConfirmationRestoresPasswordAccountAndRotatesSession() throws Exception {
        String email = "restore-password@example.com";
        Long id = auth.createUser(email, PASSWORD, "복구").getId();
        var previous = mvc.perform(login(email, PASSWORD)).andExpect(status().isOk()).andReturn();
        var previousCookie = previous.getResponse().getCookie(REMEMBER);
        deletions.requestDeletion(id);
        assertThat(auth.login(email, PASSWORD)).isNull();
        mvc.perform(login(email, "invalid")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.recoveryTicket").doesNotExist());
        var session = new MockHttpSession();
        String ticket = offer(email, session);
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
        mvc.perform(post(RECOVER).session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"recoveryTicket\":\"" + ticket + "\"}")).andExpect(status().isForbidden());
        mvc.perform(recover(new MockHttpSession(), ticket)).andExpect(status().isConflict());
        mvc.perform(recover(session, "invalid")).andExpect(status().isConflict());
        assertThat(users.findById(id).orElseThrow().isDeletionPending()).isTrue();

        var result = mvc.perform(recover(session, ticket)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andReturn();
        assertThat(session.isInvalid()).isTrue();
        var restored = (MockHttpSession) result.getRequest().getSession(false);
        mvc.perform(get("/api/auth/me").session(restored)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").cookie(result.getResponse().getCookie(REMEMBER))).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").cookie(previousCookie)).andExpect(status().isUnauthorized());
        mvc.perform(recover(restored, ticket)).andExpect(status().isConflict());
        assertThat(auth.login(email, PASSWORD).getId()).isEqualTo(id);
    }

    @Test
    void anotherAccountAndTicketsFromAnEarlierDeletionCannotRestore() throws Exception {
        String email = "restore-isolation@example.com";
        Long id = auth.createUser(email, PASSWORD, "격리").getId();
        String other = "restore-other@example.com";
        auth.createUser(other, PASSWORD, "다른 회원");
        var signedIn = mvc.perform(login(other, PASSWORD)).andExpect(status().isOk()).andReturn();
        var otherSession = (MockHttpSession) signedIn.getRequest().getSession(false);
        deletions.requestDeletion(id);
        mvc.perform(login(email, PASSWORD).session(otherSession)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        var first = new MockHttpSession();
        String old = offer(email, first);
        mvc.perform(recover(otherSession, old)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(recover(first, old).cookie(signedIn.getResponse().getCookie(REMEMBER)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(recover(first, old).header("X-Planner-User", id))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        var next = new MockHttpSession();
        String replaced = offer(email, next);
        String ticket = offer(email, next);
        mvc.perform(recover(next, replaced)).andExpect(status().isConflict());
        mvc.perform(recover(next, ticket)).andExpect(status().isOk());
        deletions.requestDeletion(id);
        mvc.perform(recover(first, old)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_RECOVERY_EXPIRED"));
        assertThat(users.findById(id).orElseThrow().isDeletionPending()).isTrue();
    }

    @Test
    void fiveMinuteTicketAndFifteenDayDeadlineAreCheckedEvenBeforeThePurgeJob() throws Exception {
        String email = "restore-expiry@example.com";
        Long id = auth.createUser(email, PASSWORD, "만료").getId();
        LocalDateTime start = LocalDateTime.now(clock);
        assertThat(deletions.requestDeletion(id).scheduledFor()).isEqualTo(start.plusDays(15));
        var session = new MockHttpSession();
        String first = offer(email, session);
        time.advance(Duration.ofMinutes(5));
        mvc.perform(recover(session, first)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_RECOVERY_EXPIRED"));
        time.advance(Duration.ofDays(15).minusMinutes(5).minusSeconds(1));
        String last = offer(email, session);
        time.advance(Duration.ofSeconds(1));
        mvc.perform(recover(session, last)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_RECOVERY_CLOSED"));
        mvc.perform(login(email, PASSWORD)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_RECOVERY_CLOSED"))
                .andExpect(jsonPath("$.recoveryTicket").doesNotExist());
        assertThat(users.findById(id).orElseThrow().isDeletionPending()).isTrue();
    }
}
