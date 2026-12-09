package com.planner.config;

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

// 독립 리뷰 A4·C2·D5: 종 버튼이 1분마다 조회해서 창을 띄워 두기만 하면 로그인이 영영 풀리지 않았고,
// 비밀번호를 바꿔도 다른 브라우저·기기에 남은 로그인은 그대로였다 (학원 PC 에 로그인해 두고 집에 간 경우).
// 문지기 2(LoginCheckInterceptor)가 이제 두 가지를 본다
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

        // 집에서 비밀번호를 바꾼다
        mvc.perform(put("/api/settings/password").session(home).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"plan-test-88\"}"))
                .andExpect(status().isNoContent());

        // 바꾼 쪽은 그대로 쓴다
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(home)).andExpect(status().isOk());
        // 학원 PC 에 남아 있던 로그인은 다음 요청(종 버튼의 조회여도)에서 끝난다
        mvc.perform(get("/api/notifications").session(classroom).header(BACKGROUND, "1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_ENDED"))
                .andExpect(jsonPath("$.message").value("다른 곳에서 비밀번호가 바뀌어서 로그아웃되었습니다. 새 비밀번호로 다시 로그인해 주세요."));
        assertThat(classroom.isInvalid()).isTrue();
        // 새 비밀번호로 다시 로그인하면 된다
        MockHttpSession again = login("sess-pw@example.com", "plan-test-88");
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(again)).andExpect(status().isOk());
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(home)).andExpect(status().isOk());
    }

    @Test
    void backgroundPollsDoNotKeepTheSessionAlive() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "sess-idle@example.com", "자리비움", "STUDENT", "SOLO");

        // 29분 전에 마지막으로 무언가를 했다. 종 버튼의 조회(사람이 누르지 않은 요청)는 통과하지만 시각을 바꾸지 않는다
        long before = minutesAgo(29);
        session.setAttribute(LoginSession.LAST_ACTIVE, before);
        mvc.perform(get("/api/notifications").session(session).header(BACKGROUND, "1")).andExpect(status().isOk());
        assertThat(session.getAttribute(LoginSession.LAST_ACTIVE)).isEqualTo(before);

        // 31분이 지나면 종 버튼의 조회가 401 을 받고 세션이 끝난다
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
        // 사람이 누른 요청이라 "마지막으로 한 시각"이 지금으로 바뀌었다
        assertThat((Long) session.getAttribute(LoginSession.LAST_ACTIVE)).isGreaterThan(minutesAgo(1));
        mvc.perform(get("/api/notifications").session(session).header(BACKGROUND, "1")).andExpect(status().isOk());

        // 사람이 누른 요청이어도 30분이 지났으면 끝낸다
        session.setAttribute(LoginSession.LAST_ACTIVE, minutesAgo(31));
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(session))
                .andExpect(status().isUnauthorized());
    }

    // 비밀번호를 바꾸는 세션은 DB 에 저장된 뒤 세션에 새 번호를 적기 전의 짧은 틈에도 끝나지 않는다 (같은 브라우저의 다른 탭 요청)
    @Test
    void theChangingSessionSurvivesTheGapBeforeItGetsTheNewVersion() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "sess-gap@example.com", "틈", "STUDENT", "SOLO");
        long id = userIdOf(session);

        // 바꾸기를 시작하며 "곧 바뀔 번호"(1)를 적어 두고, DB 에는 저장됐지만 세션의 번호(0)는 아직 그대로인 순간
        session.setAttribute(LoginSession.PENDING_VERSION, 1);
        assertThat(settingsService.changePassword(id, "plan-test-77", "plan-test-88")).isTrue();
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(session)).andExpect(status().isOk());

        // "곧 바뀔 번호"가 없는데 번호가 다르면 끝낸다
        session.removeAttribute(LoginSession.PENDING_VERSION);
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(session))
                .andExpect(status().isUnauthorized());
    }

    // 운영자가 계정을 지운 뒤 그 계정의 열린 창이 계속 일정을 넣던 일도 막는다 (독립 리뷰 B1 의 작은 경우)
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
