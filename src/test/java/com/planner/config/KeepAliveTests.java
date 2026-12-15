package com.planner.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.auth.LoginSession;
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class KeepAliveTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private Clock clock;

    private long minutesAgo(long minutes) {
        return clock.millis() - Duration.ofMinutes(minutes).toMillis();
    }

    private String userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return String.valueOf(((Number) JsonPath.read(body, "$.id")).longValue());
    }

    @Test
    void typingKeepsTheSessionAlive() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "alive-typing@example.com", "글쓰는중", "JOB_SEEKER", "SOLO");

        session.setAttribute(LoginSession.LAST_ACTIVE, minutesAgo(29));
        mvc.perform(get("/api/auth/alive").session(session).header("X-Planner-User", userIdOf(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idleSeconds").value(1800));
        assertThat((Long) session.getAttribute(LoginSession.LAST_ACTIVE)).isGreaterThan(minutesAgo(1));

        mvc.perform(get("/api/interview").session(session)).andExpect(status().isOk());
    }

    @Test
    void itCannotWakeAnEndedSessionOrAnotherAccount() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "alive-ended@example.com", "늦음", "JOB_SEEKER", "SOLO");
        String me = userIdOf(session);

        mvc.perform(get("/api/auth/alive").session(session).header("X-Planner-User", "999999"))
                .andExpect(status().isConflict());

        session.setAttribute(LoginSession.LAST_ACTIVE, minutesAgo(31));
        mvc.perform(get("/api/auth/alive").session(session).header("X-Planner-User", me))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_ENDED"));
        assertThat(session.isInvalid()).isTrue();

        mvc.perform(get("/api/auth/alive")).andExpect(status().isUnauthorized());
    }

}
