package com.planner.calendar;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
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
class ScheduleRevisionTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CalendarService calendarService;

    @Autowired
    private ScheduleRepository scheduleRepository;

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions putSchedule(MockHttpSession session, long id, String json) throws Exception {
        return mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String edit(String start, boolean privateToMe, long revision) {
        return "{\"date\":\"2030-12-20\",\"startTime\":\"" + start + "\",\"title\":\"산부인과 진료\",\"privateToMe\":"
                + privateToMe + ",\"revision\":" + revision + "}";
    }

    private long sharedScheduleInATeam(MockHttpSession owner, MockHttpSession teammate, String name) throws Exception {
        String team = mvc.perform(post("/api/teams").session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(team, "$.team.inviteCode");
        mvc.perform(post("/api/teams/join").session(teammate).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isOk());
        String created = mvc.perform(post("/api/schedules").session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-20\",\"startTime\":\"14:00\",\"title\":\"산부인과 진료\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.privateToMe").value(false))
                .andExpect(jsonPath("$.revision").value(0))
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(created, "$.id")).longValue();
    }

    private ResultActions sync(MockHttpSession session, String cursor) throws Exception {
        return mvc.perform(get("/api/calendar").session(session).param("month", "2030-12").param("cursor", cursor))
                .andExpect(status().isOk());
    }

    @Test
    void personalCursorTracksEditsAndDeletesAndCannotCrossAccounts() throws Exception {
        var owner = TestAccounts.surveyed(mvc, "sync-owner@example.com", "동기화", "STUDENT", "TEAM");
        var other = TestAccounts.surveyed(mvc, "sync-other@example.com", "다른회원", "STUDENT", "TEAM");
        String initial = sync(owner, "start").andExpect(jsonPath("$.reset").value(true))
                .andReturn().getResponse().getContentAsString();
        String start = JsonPath.read(initial, "$.cursor");
        long id = sharedScheduleInATeam(owner, other, "동기화 팀");
        String created = sync(owner, start).andExpect(jsonPath("$.reset").value(false))
                .andExpect(jsonPath("$.schedules.upserts[0].id").value(id))
                .andReturn().getResponse().getContentAsString();
        String cursor = JsonPath.read(created, "$.cursor");
        sync(other, cursor).andExpect(jsonPath("$.reset").value(true))
                .andExpect(jsonPath("$.schedules.deleted").isEmpty())
                .andExpect(jsonPath("$.schedules.upserts").isEmpty());
        sync(owner, cursor).andExpect(jsonPath("$.cursor").value(cursor))
                .andExpect(jsonPath("$.schedules.upserts").isEmpty());
        putSchedule(owner, id, edit("15:00", true, 0)).andExpect(status().isOk());
        sync(owner, cursor).andExpect(jsonPath("$.schedules.upserts[0].revision").value(1));
        mvc.perform(delete("/api/schedules/" + id).param("revision", "1").session(owner).header(HEADER, "fetch"))
                .andExpect(status().is2xxSuccessful());
        sync(owner, cursor).andExpect(jsonPath("$.schedules.deleted[0]").value(id))
                .andExpect(jsonPath("$.schedules.upserts").isEmpty());
    }

    @Test
    void staleEditFormCannotTurnAPrivateScheduleBackToShared() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "rev-owner@example.com", "주인", "STUDENT", "TEAM");
        MockHttpSession teammate = TestAccounts.surveyed(mvc, "rev-mate@example.com", "팀원", "STUDENT", "TEAM");
        long id = sharedScheduleInATeam(owner, teammate, "판 번호 팀");

        putSchedule(owner, id, edit("14:00", true, 0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.privateToMe").value(true))
                .andExpect(jsonPath("$.revision").value(1));

        putSchedule(owner, id, edit("15:00", false, 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEDULE_CHANGED"));

        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(teammate))
                .andExpect(jsonPath("$.members[0].schedules").isEmpty());
        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(owner))
                .andExpect(jsonPath("$.members[0].schedules").isEmpty());
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(owner))
                .andExpect(jsonPath("$.schedules[0].privateToMe").value(true))
                .andExpect(jsonPath("$.schedules[0].startTime").value("14:00"))
                .andExpect(jsonPath("$.schedules[0].revision").value(1));

        putSchedule(owner, id, edit("15:00", true, 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startTime").value("15:00"))
                .andExpect(jsonPath("$.revision").value(2));
    }

    @Test
    void editWithoutRevisionOrPrivateFlagIsRejected() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "rev-missing@example.com", "빠짐", "STUDENT", "TEAM");
        MockHttpSession teammate = TestAccounts.surveyed(mvc, "rev-missing-mate@example.com", "팀원", "STUDENT", "TEAM");
        long id = sharedScheduleInATeam(owner, teammate, "빠짐 팀");
        putSchedule(owner, id, edit("14:00", true, 0)).andExpect(status().isOk());

        putSchedule(owner, id, "{\"date\":\"2030-12-20\",\"startTime\":\"16:00\",\"title\":\"산부인과 진료\",\"privateToMe\":false}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요."));
        putSchedule(owner, id, "{\"date\":\"2030-12-20\",\"startTime\":\"16:00\",\"title\":\"산부인과 진료\",\"revision\":1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("나만 보기를 켤지 끌지 다시 골라 주세요."));
        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(teammate))
                .andExpect(jsonPath("$.members[0].schedules").isEmpty());
        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(owner))
                .andExpect(jsonPath("$.members[0].schedules").isEmpty());
    }

    @Test
    void staleDeleteIsRejected() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "rev-delete@example.com", "지움", "STUDENT", "TEAM");
        MockHttpSession teammate = TestAccounts.surveyed(mvc, "rev-delete-mate@example.com", "팀원", "STUDENT", "TEAM");
        long id = sharedScheduleInATeam(owner, teammate, "지움 팀");
        putSchedule(owner, id, edit("09:00", false, 0)).andExpect(status().isOk());

        mvc.perform(delete("/api/schedules/" + id).param("revision", "0").session(owner).header(HEADER, "fetch"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEDULE_CHANGED"));
        mvc.perform(delete("/api/schedules/" + id).session(owner).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        assertThat(scheduleRepository.findById(id)).isPresent();

        mvc.perform(delete("/api/schedules/" + id).param("revision", "1").session(teammate).header(HEADER, "fetch"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/schedules/" + id).param("revision", "1").session(owner).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        assertThat(scheduleRepository.findById(id)).isEmpty();
    }

    @Test
    void twoSavesFromTheSameRevisionAtOnceOnlyOneWins() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "rev-race@example.com", "동시", "STUDENT", "SOLO");
        long userId = userIdOf(owner);
        for (int round = 0; round < 20; round++) {
            String created = mvc.perform(post("/api/schedules").session(owner).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"date\":\"2030-11-01\",\"startTime\":\"10:00\",\"title\":\"경합" + round + "\"}"))
                    .andReturn().getResponse().getContentAsString();
            long id = ((Number) JsonPath.read(created, "$.id")).longValue();
            String title = "경합" + round;
            List<Callable<Object>> jobs = new ArrayList<>();
            for (boolean privateToMe : new boolean[] { true, false }) {
                jobs.add(() -> calendarService.updateSchedule(userId, id, 0L,
                        new CalendarService.ScheduleInput(java.time.LocalDate.of(2030, 11, 1),
                                java.time.LocalTime.of(10, 0), null, title, null, privateToMe)));
            }

            List<Object> results = Together.run(jobs);

            long saved = results.stream().filter(r -> r instanceof Schedule).count();
            long refused = results.stream().filter(r -> r instanceof CalendarRuleException e
                    && e.getStatus().value() == 409).count();
            assertThat(saved).as("round %d %s", round, results).isEqualTo(1);
            assertThat(refused).as("round %d %s", round, results).isEqualTo(1);
            assertThat(scheduleRepository.findById(id).orElseThrow().getRevision()).isEqualTo(1);
        }
    }

}
