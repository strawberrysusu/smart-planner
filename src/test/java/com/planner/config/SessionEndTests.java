package com.planner.config;

import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.auth.LoginSession;
import com.planner.settings.SettingsService;
import com.planner.support.TestAccounts;
import com.planner.user.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class SessionEndTests {

    private static final String BACKGROUND = LoginCheckInterceptor.BACKGROUND_HEADER;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private Clock clock;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SettingsService settingsService;

    private MockHttpSession login(String email, String password) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private long minutesAgo(long minutes) {
        return clock.millis() - Duration.ofMinutes(minutes).toMillis();
    }

    @Test
    void passwordChangeEndsTheOtherSessionsButNotThisOne() throws Exception {
        MockHttpSession home = TestAccounts.surveyed(mvc, "sess-pw@example.com", "집", "STUDENT", "SOLO");
        MockHttpSession classroom = login("sess-pw@example.com", "plan-test-77");
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(classroom)).andExpect(status().isOk());

        mvc.perform(put("/api/settings/password").session(home).headers(settingsHeaders(mvc, home)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"plan-test-88\"}"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/calendar").param("month", "2030-12").session(home)).andExpect(status().isOk());
        mvc.perform(get("/api/notifications").session(classroom).header(BACKGROUND, "1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_ENDED"))
                .andExpect(jsonPath("$.message").value("비밀번호가 변경되었거나 아이디 연동이 해제되어 로그아웃되었습니다. 다시 로그인해 주세요."));
        assertThat(classroom.isInvalid()).isTrue();
        MockHttpSession again = login("sess-pw@example.com", "plan-test-88");
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(again)).andExpect(status().isOk());
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(home)).andExpect(status().isOk());
    }

    @Test
    void backgroundPollsDoNotKeepTheSessionAlive() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "sess-idle@example.com", "자리비움", "STUDENT", "SOLO");

        long before = minutesAgo(29);
        session.setAttribute(LoginSession.LAST_ACTIVE, before);
        mvc.perform(get("/api/notifications").session(session).header(BACKGROUND, "1")).andExpect(status().isOk());
        assertThat(session.getAttribute(LoginSession.LAST_ACTIVE)).isEqualTo(before);

        session.setAttribute(LoginSession.LAST_ACTIVE, minutesAgo(31));
        mvc.perform(get("/api/notifications").session(session).header(BACKGROUND, "1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_ENDED"))
                .andExpect(jsonPath("$.message").value("30분 동안 쓰지 않아서 로그아웃되었습니다. 다시 로그인해 주세요."));
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void requestsThePersonMadeKeepTheSessionAlive() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "sess-active@example.com", "쓰는중", "STUDENT", "SOLO");

        session.setAttribute(LoginSession.LAST_ACTIVE, minutesAgo(29));
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(session)).andExpect(status().isOk());
        assertThat((Long) session.getAttribute(LoginSession.LAST_ACTIVE)).isGreaterThan(minutesAgo(1));
        mvc.perform(get("/api/notifications").session(session).header(BACKGROUND, "1")).andExpect(status().isOk());

        session.setAttribute(LoginSession.LAST_ACTIVE, minutesAgo(31));
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(session))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void theChangingSessionSurvivesTheGapBeforeItGetsTheNewVersion() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "sess-gap@example.com", "틈", "STUDENT", "SOLO");
        long id = userIdOf(session);

        session.setAttribute(LoginSession.PENDING_VERSION, 1);
        assertThat(settingsService.changePassword(id, "plan-test-77", "plan-test-88")).isTrue();
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(session)).andExpect(status().isOk());

        session.removeAttribute(LoginSession.PENDING_VERSION);
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(session))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aDeletedAccountsSessionEnds() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "sess-gone@example.com", "지워짐", "STUDENT", "SOLO");
        long id = userIdOf(session);
        userRepository.deleteById(id);

        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-01\",\"startTime\":\"10:00\",\"title\":\"남은 창\"}"))
                .andExpect(status().isUnauthorized());
        assertThat(session.isInvalid()).isTrue();
    }

}
