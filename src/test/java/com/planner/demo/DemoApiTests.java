package com.planner.demo;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.InstantSource;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import org.springframework.test.web.servlet.ResultActions;

import com.planner.auth.LoginSession;
import com.planner.config.TimeConfig;
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class DemoApiTests {
    private static final String BASE = "/api/demo";
    private static final String ADD = BASE + "/schedules";
    private static final String VALID = """
            {"title":"자료 조사","date":"2028-02-29","time":"09:05"}
            """;

    @TestConfiguration(proxyBeanMethods = false)
    static class Fixture {
        volatile Instant now = Instant.parse("2030-01-01T00:00:00Z");
        @Bean @Primary Clock testClock() { return ((InstantSource) () -> now).withZone(TimeConfig.ZONE); }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired DemoService demo;
    @Autowired Fixture time;

    @BeforeEach
    void clearDemoRows() {
        db.update("delete from demo_schedules");
        time.now = time.now.plusSeconds(60);
    }

    private MockHttpSession start() throws Exception {
        return (MockHttpSession) mvc.perform(get(BASE))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.currentUserId").value(1))
                .andExpect(jsonPath("$.users[0].nickname").value("하늘"))
                .andExpect(jsonPath("$.teamMembers[1].userId").value(2))
                .andExpect(jsonPath("$.teams[0].name").value("플래너 연구팀"))
                .andExpect(jsonPath("$.schedules.length()").value(2))
                .andExpect(jsonPath("$.titleOptions.length()").value(4))
                .andExpect(jsonPath("$.limit").value(12))
                .andReturn().getRequest().getSession(false);
    }

    private ResultActions add(MockHttpSession session, String body) throws Exception {
        return mvc.perform(post(ADD).session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private int rowCount() {
        return db.queryForObject("select count(*) from demo_schedules", Integer.class);
    }

    @Test
    void onlyAddedRowsAreStoredAndResetIsScopedToOneSession() throws Exception {
        MockHttpSession a = start();
        MockHttpSession b = start();
        assertThat(rowCount()).isZero();
        add(a, VALID).andExpect(status().isCreated())
                .andExpect(jsonPath("$.schedules[2].id").value(3))
                .andExpect(jsonPath("$.schedules[2].userId").value(1))
                .andExpect(jsonPath("$..sessionKey").isEmpty())
                .andExpect(jsonPath("$..expiresAt").isEmpty());
        String key = db.queryForObject("select session_key from demo_schedules where id = 3 and user_id = 1", String.class);
        assertThat(key).isNotBlank().isNotEqualTo(a.getId());
        mvc.perform(get(BASE).session(b).param("sessionKey", key)).andExpect(jsonPath("$.schedules.length()").value(2));
        add(b, VALID.replace("자료 조사", "코드 리뷰")).andExpect(status().isCreated());
        assertThat(rowCount()).isEqualTo(2);
        mvc.perform(get(BASE).session(a)).andExpect(jsonPath("$.schedules[2].title").value("자료 조사"))
                .andExpect(jsonPath("$.schedules[2].date").value("2028-02-29"))
                .andExpect(jsonPath("$.schedules[2].time").value("09:05"));
        mvc.perform(delete(BASE).session(a).header(HEADER, "fetch"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.schedules.length()").value(2));
        assertThat(db.queryForList("select title from demo_schedules", String.class)).containsExactly("코드 리뷰");
        mvc.perform(get(BASE).session(b)).andExpect(jsonPath("$.schedules[2].title").value("코드 리뷰"));
    }

    @Test
    void realSessionAndRealCalendarRemainSeparate() throws Exception {
        var session = TestAccounts.surveyed(mvc, "demo@example.com", "개인계정", "STUDENT", "SOLO");
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date":"2028-02-29","startTime":"09:05","endTime":"10:00","title":"개인 일정"}
                                """))
                .andExpect(status().isCreated());
        String id = session.getId();
        Object user = session.getAttribute(LoginSession.USER_ID);
        Object active = session.getAttribute(LoginSession.LAST_ACTIVE);
        time.now = time.now.plusSeconds(10);
        String response = mvc.perform(get(BASE).session(session)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(response).doesNotContain("개인계정", "개인 일정", "demo@example.com");
        add(session, VALID).andExpect(status().isCreated());
        mvc.perform(delete(BASE).session(session).header(HEADER, "fetch")).andExpect(status().isOk());
        assertThat(session.getId()).isEqualTo(id);
        assertThat(session.getAttribute(LoginSession.USER_ID)).isEqualTo(user);
        assertThat(session.getAttribute(LoginSession.LAST_ACTIVE)).isEqualTo(active);
        assertThat(db.queryForList("select title from schedules", String.class)).containsExactly("개인 일정");
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk());
    }

    @Test
    void publicDemoStillRequiresWriteHeaderAndDoesNotAuthorizeOtherApis() throws Exception {
        var session = start();
        mvc.perform(post(ADD).session(session).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isForbidden());
        mvc.perform(delete(BASE).session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(VALID)).andExpect(status().isUnauthorized());
        assertThat(rowCount()).isZero();
    }

    @Test
    void rejectsUnlistedOrInvalidInputAndIdentityOverrides() throws Exception {
        var session = start();
        for (String input : List.of("", "null", "{}", VALID.replace("자료 조사", "직접 쓴 제목"),
                VALID.replace("2028-02-29", "1899-12-31"), VALID.replace("2028-02-29", "3000-01-01"),
                VALID.replace("2028", "2027"), VALID.replace("09:05", "24:00"), VALID.replace("09:05", "09:00:00"),
                VALID.replace("{", "{\"userId\":2,"), VALID.replace("{", "{\"sessionKey\":\"x\","))) {
            add(session, input).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
        }
        add(session, " ".repeat(1025)).andExpect(status().is(413));
        assertThat(rowCount()).isZero();
    }

    @Test
    void missingOrExpiredSessionRequiresAFreshReadAndOnlyExpiredRowsArePurged() throws Exception {
        add(new MockHttpSession(), VALID).andExpect(status().isGone());
        var a = start();
        time.now = time.now.plusSeconds(1799);
        add(a, VALID).andExpect(status().isCreated());
        var b = start();
        add(b, VALID.replace("자료 조사", "팀 회의")).andExpect(status().isCreated());
        time.now = time.now.plusSeconds(1);
        add(a, VALID).andExpect(status().isGone());
        mvc.perform(delete(BASE).session(a).header(HEADER, "fetch")).andExpect(status().isGone());
        mvc.perform(get(BASE).session(a)).andExpect(jsonPath("$.schedules.length()").value(2));
        demo.purgeExpired();
        assertThat(db.queryForList("select title from demo_schedules", String.class)).containsExactly("팀 회의");
    }

    @Test
    void concurrentSubmissionsCannotOverfillTheLastSlot() throws Exception {
        var session = start();
        for (int i = 0; i < 9; i++) add(session, VALID).andExpect(status().isCreated());
        var pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> submit = () -> add(session, VALID).andReturn().getResponse().getStatus();
            var one = pool.submit(submit);
            var two = pool.submit(submit);
            assertThat(List.of(one.get(10, TimeUnit.SECONDS), two.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(rowCount()).isEqualTo(10);
        mvc.perform(get(BASE).session(session)).andExpect(jsonPath("$.schedules[11].id").value(12));
    }

    @Test
    void changingSessionDoesNotBypassIpWriteLimit() throws Exception {
        for (int i = 0; i < 60; i++) {
            mvc.perform(delete(BASE).header(HEADER, "fetch")).andExpect(status().isGone());
        }
        add(start(), VALID).andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "60"));
        assertThat(rowCount()).isZero();
    }
}
