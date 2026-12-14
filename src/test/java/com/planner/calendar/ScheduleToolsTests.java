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
            {"date":"2031-07-10","allDay":true,"endTime":"12:00","remindMinutes":10,"title":"연차",
             "memo":"  Map_100%  ","location":"서울역","privateToMe":true,"requestId":"day-one"}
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
        String result = send(user, "/api/schedules", body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(result, "$.id")).longValue();
    }

    private ResultActions search(MockHttpSession user, String query) throws Exception {
        return mvc.perform(get("/api/schedules/search").session(user).param("q", query));
    }

    private void remove(MockHttpSession user, long id) throws Exception {
        mvc.perform(delete("/api/schedules/" + id).param("revision", "0").session(user).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
    }

    private ResultActions restore(MockHttpSession user) throws Exception {
        return send(user, "/api/schedules/restore", "{\"date\":\"" + DATE + "\"}");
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
                .andExpect(jsonPath("$.schedules[0].allDay").value(true))
                .andExpect(jsonPath("$.schedules[0].startTime").value("00:00"))
                .andExpect(jsonPath("$.schedules[0].endTime").isEmpty())
                .andExpect(jsonPath("$.schedules[0].remindMinutes").isEmpty())
                .andExpect(jsonPath("$.schedules[0].memo").value("Map_100%"))
                .andExpect(jsonPath("$.schedules[0].location").value("서울역"));
        assertThat(schedules.findById(id).orElseThrow().getRemindAt()).isNull();
        mvc.perform(get("/api/teams/calendar").session(mate).param("month", "2031-07"))
                .andExpect(jsonPath("$.members[0].schedules[0].allDay").value(true))
                .andExpect(jsonPath("$.members[0].schedules[0].title").value("비공개 일정"))
                .andExpect(jsonPath("$.members[0].schedules[0].memo").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.members[0].schedules[0].location").doesNotHaveJsonPath());
        mvc.perform(put("/api/schedules/" + id).session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"date":"2031-07-10","startTime":"13:30","allDay":false,"title":"회의",
                                 "memo":"준비","location":"회사","privateToMe":false,"revision":0}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allDay").value(false))
                .andExpect(jsonPath("$.memo").value("준비")).andExpect(jsonPath("$.location").value("회사"));
        mvc.perform(put("/api/schedules/" + id).session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(ALL_DAY.replace("\"requestId\":\"day-one\"", "\"revision\":1")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allDay").value(true))
                .andExpect(jsonPath("$.startTime").value("00:00")).andExpect(jsonPath("$.remindMinutes").isEmpty());
    }

    @Test
    void searchIsScopedLiteralAndAcrossMonths() throws Exception {
        MockHttpSession user = account("search");
        long id = create(user, ALL_DAY);
        create(account("other"), ALL_DAY);
        create(user, "{\"date\":\"2032-12-10\",\"title\":\"Map 확인\",\"startTime\":\"12:30\"}");
        search(user, " map ").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(id)).andExpect(jsonPath("$[1].allDay").value(false));
        for (String query : List.of("서울", "연차", "_", "%")) {
            search(user, query).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(id));
        }
        search(user, " ").andExpect(status().isBadRequest());
        send(user, "/api/schedules", ALL_DAY.replace("Map_100%", "가".repeat(501))).andExpect(status().isBadRequest());
        send(user, "/api/schedules", ALL_DAY.replace("서울역", "가".repeat(101))).andExpect(status().isBadRequest());
    }

    @Test
    void restoreUsesDeletionOrderAndNeverCreatesDuplicates() throws Exception {
        MockHttpSession user = account("restore");
        long first = create(user, ALL_DAY);
        long second = create(user, ALL_DAY.replace("day-one", "day-two"));
        remove(user, second);
        remove(user, first);
        search(user, "서울역").andExpect(jsonPath("$").isEmpty());
        restore(account("outsider")).andExpect(status().isNotFound());
        send(user, "/api/schedules/restore", "{\"date\":\"2031-07-11\"}").andExpect(status().isNotFound());
        send(user, "/api/schedules/restore", "{\"date\":\"2031-02-30\"}").andExpect(status().isBadRequest());
        send(user, "/api/schedules", ALL_DAY).andExpect(status().isConflict());
        restore(user).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(first))
                .andExpect(jsonPath("$.revision").value(1)).andExpect(jsonPath("$.privateToMe").value(true))
                .andExpect(jsonPath("$.memo").value("Map_100%")).andExpect(jsonPath("$.allDay").value(true));
        send(user, "/api/schedules", ALL_DAY).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(first));
        Callable<Object> job = () -> restore(user).andReturn().getResponse().getStatus();
        assertThat(Together.run(List.of(job, job))).containsExactlyInAnyOrder(200, 404);
        search(user, "서울역").andExpect(jsonPath("$.length()").value(2));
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
        restore(user).andExpect(status().isBadRequest());
        assertThat(schedules.findById(id)).isEmpty();
    }
}
