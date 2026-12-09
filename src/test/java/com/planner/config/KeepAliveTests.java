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

// Codex 3차 1번: 면접 답처럼 긴 글은 쓰는 동안 서버에 요청이 하나도 가지 않아서, 30분 로그아웃이 쓰는 도중에 왔다.
// 이제 화면은 사람이 글을 쓰는 동안 몇 분에 한 번 GET /api/auth/alive 를 보낸다 (사람이 한 요청, 머리글 X-Planner-Background 없음).
// 이 주소도 다른 주소와 똑같이 문지기 셋(로그인·30분·계정 확인)을 지난다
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

        // 29분 동안 다른 요청 없이 글만 썼다. "아직 쓰고 있어요"가 마지막으로 한 시각을 지금으로 바꾼다
        session.setAttribute(LoginSession.LAST_ACTIVE, minutesAgo(29));
        mvc.perform(get("/api/auth/alive").session(session).header("X-Planner-User", userIdOf(session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idleSeconds").value(1800));
        assertThat((Long) session.getAttribute(LoginSession.LAST_ACTIVE)).isGreaterThan(minutesAgo(1));

        // 그래서 그 뒤의 저장도 통과한다
        mvc.perform(get("/api/interview").session(session)).andExpect(status().isOk());
    }

    @Test
    void itCannotWakeAnEndedSessionOrAnotherAccount() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "alive-ended@example.com", "늦음", "JOB_SEEKER", "SOLO");
        String me = userIdOf(session);

        // 다른 탭에서 계정이 바뀐 화면이 보낸 것이면 409 (문지기 3)
        mvc.perform(get("/api/auth/alive").session(session).header("X-Planner-User", "999999"))
                .andExpect(status().isConflict());

        // 이미 30분이 지났으면 살리지 못하고 끝난다 (문지기 2)
        session.setAttribute(LoginSession.LAST_ACTIVE, minutesAgo(31));
        mvc.perform(get("/api/auth/alive").session(session).header("X-Planner-User", me))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_ENDED"));
        assertThat(session.isInvalid()).isTrue();

        // 로그인하지 않았으면 401
        mvc.perform(get("/api/auth/alive")).andExpect(status().isUnauthorized());
    }

}
