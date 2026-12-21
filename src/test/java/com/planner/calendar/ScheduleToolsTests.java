package com.planner.calendar;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ScheduleToolsTests {
    private static final String DATE = "2031-07-10";
    private static final String ALL_DAY = """
            {"date":"2031-07-10","endDate":"2031-07-10","startTime":"00:00","endTime":"23:59","title":"연차",
             "memo":"  Map_100%  ","memoShared":true,"address":"서울역","privateToMe":true,"requestId":"day-one"}
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ScheduleRepository schedules;

    private MockHttpSession account(String name) throws Exception {
        return TestAccounts.surveyed(mvc, "tools-" + name + "@example.com", name, "STUDENT", "TEAM");
    }

    private ResultActions send(MockHttpSession session, String path, String body) throws Exception {
        return mvc.perform(post(path).session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private long create(MockHttpSession user, String body) throws Exception {
        String result = send(user, "/api/schedules/range", body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(result, "$.id")).longValue();
    }

    private ResultActions search(MockHttpSession user, String query) throws Exception {
        return mvc.perform(get("/api/calendar/search").session(user).param("q", query));
    }

    private void remove(MockHttpSession user, long id) throws Exception {
        mvc.perform(delete("/api/schedules/" + id).param("revision", "0").session(user).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
    }

    private ResultActions trash(MockHttpSession user) throws Exception {
        return mvc.perform(get("/api/calendar/trash").session(user)).andExpect(status().isOk());
    }

    private ResultActions restore(MockHttpSession user, long id, long revision) throws Exception {
        return mvc.perform(post("/api/calendar/trash/{id}/restore", id).session(user).header(HEADER, "fetch")
                .param("revision", Long.toString(revision)));
    }

    @Test
    void allDayDetailsArePersonalAndEditable() throws Exception {
        MockHttpSession owner = account("detail");
        MockHttpSession mate = account("mate");
        String team = send(owner, "/api/teams", "{\"name\":\"일정팀\"}").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(team, "$.team.inviteCode");
        send(mate, "/api/teams/join", "{\"inviteCode\":\"" + code + "\"}").andExpect(status().isOk());
        long id = create(owner, ALL_DAY);
        mvc.perform(get("/api/calendar").session(owner).param("month", "2031-07"))
                .andExpect(jsonPath("$.schedules[0].memoShared").value(true))
                .andExpect(jsonPath("$.schedules[0].startTime").value("00:00"))
                .andExpect(jsonPath("$.schedules[0].endTime").value("23:59"))
                .andExpect(jsonPath("$.schedules[0].remindMinutes").isEmpty())
                .andExpect(jsonPath("$.schedules[0].memo").value("Map_100%"))
                .andExpect(jsonPath("$.schedules[0].address").value("서울역"));
        assertThat(schedules.findById(id).orElseThrow().getRemindAt()).isNull();
        mvc.perform(get("/api/teams/calendar").session(mate).param("month", "2031-07"))
                .andExpect(jsonPath("$.members[0].schedules[0].allDay").doesNotExist())
                .andExpect(jsonPath("$.members[0].schedules[0].startTime").value("00:00"))
                .andExpect(jsonPath("$.members[0].schedules[0].endTime").value("23:59"))
                .andExpect(jsonPath("$.members[0].schedules[0].memoShared").value(false))
                .andExpect(jsonPath("$.members[0].schedules[0].title").value("비공개 일정"))
                .andExpect(jsonPath("$.members[0].schedules[0].memo").doesNotExist())
                .andExpect(jsonPath("$.members[0].schedules[0].address").doesNotExist());
        mvc.perform(put("/api/schedules/range/" + id).session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"date":"2031-07-10","endDate":"2031-07-10","startTime":"13:30","memoShared":false,"title":"회의",
                                 "memo":"준비","address":"회사","privateToMe":false,"revision":0}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.startTime").value("13:30"))
                .andExpect(jsonPath("$.memoShared").value(false))
                .andExpect(jsonPath("$.memo").value("준비")).andExpect(jsonPath("$.address").value("회사"));
        mvc.perform(put("/api/schedules/range/" + id).session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(ALL_DAY.replace("\"requestId\":\"day-one\"", "\"revision\":1")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.endTime").value("23:59"))
                .andExpect(jsonPath("$.startTime").value("00:00")).andExpect(jsonPath("$.remindMinutes").isEmpty());
    }

    @Test
    void searchIsScopedLiteralAndAcrossMonths() throws Exception {
        MockHttpSession user = account("search");
        long id = create(user, ALL_DAY);
        create(account("other"), ALL_DAY);
        long later = create(user, "{\"date\":\"2032-12-10\",\"title\":\"Map 확인\",\"startTime\":\"12:30\"}");
        search(user, " map ").andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(id)).andExpect(jsonPath("$.items[1].id").value(later))
                .andExpect(jsonPath("$.items[1].startTime").value("12:30"));
        for (String query : List.of("서울", "연차", "_", "%")) {
            search(user, query).andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].id").value(id));
        }
        search(user, " ").andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(2));
        search(user, "가".repeat(101)).andExpect(status().isBadRequest());
        send(user, "/api/schedules/range", ALL_DAY.replace("Map_100%", "가".repeat(2001))).andExpect(status().isBadRequest());
        send(user, "/api/schedules/range", ALL_DAY.replace("서울역", "가".repeat(301))).andExpect(status().isBadRequest());
    }

    @Test
    void restoreUsesDeletionOrderAndNeverCreatesDuplicates() throws Exception {
        MockHttpSession user = account("restore");
        long first = create(user, ALL_DAY);
        long second = create(user, ALL_DAY.replace("day-one", "day-two"));
        remove(user, second);
        remove(user, first);
        search(user, "서울역").andExpect(jsonPath("$.items").isEmpty());
        trash(user).andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(first)).andExpect(jsonPath("$.items[0].revision").value(1))
                .andExpect(jsonPath("$.items[1].id").value(second)).andExpect(jsonPath("$.items[1].revision").value(1));
        MockHttpSession outsider = account("outsider");
        trash(outsider).andExpect(jsonPath("$.items").isEmpty());
        restore(outsider, first, 1).andExpect(status().isNotFound());
        restore(user, first, 0).andExpect(status().isConflict());
        mvc.perform(get("/api/calendar/trash").session(user).param("page", "-1")).andExpect(status().isBadRequest());
        send(user, "/api/schedules/range", ALL_DAY).andExpect(status().isConflict());
        restore(user, first, 1).andExpect(status().isNoContent());
        restore(user, first, 1).andExpect(status().isNotFound());
        send(user, "/api/schedules/range", ALL_DAY).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(first))
                .andExpect(jsonPath("$.revision").value(2)).andExpect(jsonPath("$.privateToMe").value(true))
                .andExpect(jsonPath("$.memo").value("Map_100%")).andExpect(jsonPath("$.memoShared").value(true))
                .andExpect(jsonPath("$.address").value("서울역")).andExpect(jsonPath("$.startTime").value("00:00"))
                .andExpect(jsonPath("$.endTime").value("23:59"));
        restore(user, second, 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_SCHEDULE"));
        trash(user).andExpect(jsonPath("$.items.length()").value(1));
        Callable<Object> job = () -> mvc.perform(post("/api/calendar/trash/{id}/restore", second)
                .session(user).header(HEADER, "fetch").param("revision", "1").param("keepBoth", "true"))
                .andReturn().getResponse().getStatus();
        assertThat(Together.run(List.of(job, job))).containsExactlyInAnyOrder(204, 404);
        trash(user).andExpect(jsonPath("$.items").isEmpty());
        search(user, "서울역").andExpect(jsonPath("$.items.length()").value(2));
    }

    @Test
    void restoreRespectsDailyLimit() throws Exception {
        MockHttpSession user = account("full");
        long id = create(user, ALL_DAY);
        Long owner = schedules.findById(id).orElseThrow().getUserId();
        remove(user, id);
        for (int i = 0; i < Schedule.MAX_PER_DAY; i++) {
            schedules.save(new Schedule(owner, LocalDate.parse(DATE), LocalTime.NOON, null, "일정", null, false));
        }
        restore(user, id, 1).andExpect(status().isConflict());
        trash(user).andExpect(jsonPath("$.items[0].id").value(id));
        assertThat(schedules.findById(id)).isEmpty();
    }

    @Test
    void explicitTimedRangeStaysDistinctFromLegacyAllDay() throws Exception {
        var user = account("explicit");
        long first = create(user, ALL_DAY);
        assertThat(schedules.findById(first).orElseThrow().getRevision()).isZero();
        var timed = ALL_DAY.replace("day-one", "timed").replace("{", """
                {"allDay":false,"preventDuplicate":true,
                """);
        long second = create(user, timed);
        search(user, "연차").andExpect(jsonPath("$.items[0].allDay").value(true))
                .andExpect(jsonPath("$.items[1].allDay").doesNotExist());
        remove(user, second);
        trash(user).andExpect(jsonPath("$.items[0].allDay").value(false));
        restore(user, second, 1).andExpect(status().is2xxSuccessful());
        mvc.perform(get("/api/calendar").session(user).param("month", "2031-07"))
                .andExpect(jsonPath("$.schedules[?(@.id == " + second + ")].allDay").value(org.hamcrest.Matchers.contains(false)));
    }

    @Test
    void oldServerCanChangeAnAllDayScheduleToTimed(@Autowired org.springframework.jdbc.core.JdbcTemplate db)
            throws Exception {
        var user = account("rollback");
        long id = create(user, ALL_DAY);
        // 이전 jar는 all_day 열을 모른 채 시각과 revision만 바꾼다.
        db.update("update schedules set start_time = ?, end_time = ?, revision = 1 where id = ?",
                LocalTime.of(9, 0), LocalTime.of(10, 0), id);
        mvc.perform(get("/api/calendar").session(user).param("month", "2031-07"))
                .andExpect(jsonPath("$.schedules[0].startTime").value("09:00"))
                .andExpect(jsonPath("$.schedules[0].allDay").value(false));
        search(user, "연차").andExpect(jsonPath("$.items[0].allDay").doesNotExist());
    }

    @Test
    void explicitAllDayUsesMidnightForReminder() throws Exception {
        var user = account("midnight");
        send(user, "/api/schedules", """
                {"date":"2091-07-11","title":"시각 누락","allDay":false}
                """).andExpect(status().isBadRequest());
        send(user, "/api/schedules", """
                {"date":"2091-07-11","title":"잘못된 시각","startTime":"25:00","allDay":true}
                """).andExpect(status().isBadRequest());
        send(user, "/api/schedules", """
                {"date":"2091-07-11","title":"날짜만 지정","allDay":true}
                """).andExpect(status().isCreated()).andExpect(jsonPath("$.allDay").value(true))
                .andExpect(jsonPath("$.startTime").value("00:00")).andExpect(jsonPath("$.endTime").value("23:59"));
        long id = create(user, """
                {"date":"2091-07-10","startTime":"09:30","title":"휴가","allDay":true,"remindMinutes":30}
                """);
        var saved = schedules.findById(id).orElseThrow();
        assertThat(saved.getStartAt()).isEqualTo("2091-07-10T00:00");
        assertThat(saved.getRemindAt()).isEqualTo("2091-07-09T23:30");
    }
}
