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

// 독립 리뷰 B2·C1·D1·E1: 낡은 고치기 칸(다른 탭·다른 기기에서 바뀐 것을 모르는 화면)이 저장하면
// "나만 보기" 일정이 다시 공유로 바뀌어 팀원에게 제목이 보였다. 화면이 받은 판 번호(revision)를 같이 보내고,
// 서버는 일정 줄을 잠근 뒤 지금 판 번호와 다르면 아무것도 바꾸지 않고 409 로 답해야 한다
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

    // 팀장(owner)과 팀원(teammate)이 같은 팀에 있고, 팀장에게 공유 일정 하나가 있다. 그 일정 번호를 돌려준다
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

    @Test
    void staleEditFormCannotTurnAPrivateScheduleBackToShared() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "rev-owner@example.com", "주인", "STUDENT", "TEAM");
        MockHttpSession teammate = TestAccounts.surveyed(mvc, "rev-mate@example.com", "팀원", "STUDENT", "TEAM");
        long id = sharedScheduleInATeam(owner, teammate, "판 번호 팀");

        // 화면 2(휴대폰): 받은 판 번호 0 으로 "나만 보기"를 켠다 → 판 번호 1
        putSchedule(owner, id, edit("14:00", true, 0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.privateToMe").value(true))
                .andExpect(jsonPath("$.revision").value(1));

        // 화면 1(PC, 낡음): 아직 판 번호 0 의 내용(나만 보기 꺼짐)으로 시각만 15:00 으로 옮겨 저장 → 409, 아무것도 안 바뀜
        putSchedule(owner, id, edit("15:00", false, 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEDULE_CHANGED"));

        // 팀원에게는 여전히 제목이 가려져 있다
        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(teammate))
                .andExpect(jsonPath("$.members[0].schedules[0].title").value("비공개 일정"))
                .andExpect(jsonPath("$.members[0].schedules[0].privateToMe").value(true))
                .andExpect(jsonPath("$.members[0].schedules[0].startTime").value("14:00"));
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(owner))
                .andExpect(jsonPath("$.schedules[0].privateToMe").value(true))
                .andExpect(jsonPath("$.schedules[0].startTime").value("14:00"))
                .andExpect(jsonPath("$.schedules[0].revision").value(1));

        // 다시 받아 온 판 번호 1 로 고치면 된다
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

        // 판 번호가 없는 고치기(예전 화면)는 400 이고 아무것도 바뀌지 않는다
        putSchedule(owner, id, "{\"date\":\"2030-12-20\",\"startTime\":\"16:00\",\"title\":\"산부인과 진료\",\"privateToMe\":false}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요."));
        // "나만 보기"를 빼고 보낸 고치기는 공유로 보지 않고 400
        putSchedule(owner, id, "{\"date\":\"2030-12-20\",\"startTime\":\"16:00\",\"title\":\"산부인과 진료\",\"revision\":1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("나만 보기를 켤지 끌지 다시 골라 주세요."));
        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(teammate))
                .andExpect(jsonPath("$.members[0].schedules[0].title").value("비공개 일정"))
                .andExpect(jsonPath("$.members[0].schedules[0].startTime").value("14:00"));
    }

    @Test
    void staleDeleteIsRejected() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "rev-delete@example.com", "지움", "STUDENT", "TEAM");
        MockHttpSession teammate = TestAccounts.surveyed(mvc, "rev-delete-mate@example.com", "팀원", "STUDENT", "TEAM");
        long id = sharedScheduleInATeam(owner, teammate, "지움 팀");
        // 다른 화면에서 고침 → 판 번호 1
        putSchedule(owner, id, edit("09:00", false, 0)).andExpect(status().isOk());

        // 판 번호 0 을 본 낡은 화면의 지우기 → 409, 남아 있다
        mvc.perform(delete("/api/schedules/" + id).param("revision", "0").session(owner).header(HEADER, "fetch"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEDULE_CHANGED"));
        // 판 번호 없이 지우기 → 400, 남아 있다
        mvc.perform(delete("/api/schedules/" + id).session(owner).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        assertThat(scheduleRepository.findById(id)).isPresent();

        // 남의 일정은 판 번호가 맞아도 없는 것처럼 404
        mvc.perform(delete("/api/schedules/" + id).param("revision", "1").session(teammate).header(HEADER, "fetch"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/schedules/" + id).param("revision", "1").session(owner).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        assertThat(scheduleRepository.findById(id)).isEmpty();
    }

    // 같은 판 번호로 두 화면이 같은 순간에 저장하면, 일정 줄 잠금 때문에 차례로 처리되어 하나만 된다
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
