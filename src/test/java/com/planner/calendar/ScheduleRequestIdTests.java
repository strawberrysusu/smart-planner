package com.planner.calendar;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ScheduleRequestIdTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CalendarService calendarService;

    @Autowired
    private ScheduleRepository scheduleRepository;

    private MvcResult add(MockHttpSession session, String requestId) throws Exception {
        String id = requestId == null ? "" : ",\"requestId\":\"" + requestId + "\"";
        return mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2031-09-01\",\"startTime\":\"10:00\",\"title\":\"치과\"" + id + "}"))
                .andReturn();
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private static long idOf(MvcResult result) throws Exception {
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
    }

    @Test
    void theSameRequestSentAgainGivesBackTheFirstSchedule() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "reqid-again@example.com", "다시", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        String requestId = "7d3c1b0e-5c1f-4f7e-9a63-2f1c7b9e0a11";

        MvcResult first = add(session, requestId);
        MvcResult again = add(session, requestId);

        assertThat(first.getResponse().getStatus()).isEqualTo(201);
        assertThat(again.getResponse().getStatus()).isEqualTo(200);
        assertThat(idOf(again)).isEqualTo(idOf(first));
        assertThat(scheduleRepository.countByUserIdAndScheduleDate(userId, LocalDate.of(2031, 9, 1))).isEqualTo(1);
    }

    @Test
    void suggestedWalkSurvivesReloadWithoutExposingRequestIdsOrChangingManualEvents() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "walk-reload@example.com", "산책", "STUDENT", "SOLO");
        String walk = """
                {"date":"2031-09-01","startTime":"15:30","endTime":"15:50","title":"20분 리프레시 산책",
                 "privateToMe":true,"preventDuplicate":true,"requestId":"walk-1234"}
                """;
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(walk))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.suggestedWalk").value(true))
                .andExpect(jsonPath("$.requestId").doesNotExist());
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(walk.replace("walk-1234", "walk-5678")))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/calendar").param("month", "2031-09").session(session))
                .andExpect(jsonPath("$.schedules.length()").value(1))
                .andExpect(jsonPath("$.schedules[0].suggestedWalk").value(true))
                .andExpect(jsonPath("$.schedules[0].privateToMe").value(true));
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(walk.replace("walk-1234", "manual-1234").replace("09-01", "09-02")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.suggestedWalk").doesNotExist());
    }

    @Test
    void suggestedWalkStaysMarkedForItsOwnerAfterSharing() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "walk-share@example.com", "산책", "STUDENT", "TEAM");
        mvc.perform(post("/api/teams").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"산책 팀\"}"))
                .andExpect(status().isCreated());
        String walk = """
                {"date":"2031-09-03","startTime":"15:30","endTime":"15:50","title":"20분 리프레시 산책",
                 "privateToMe":true,"requestId":"walk-4321"}
                """;
        long id = idOf(mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(walk)).andExpect(status().isCreated()).andReturn());
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(walk.replace("\"privateToMe\":true", "\"privateToMe\":false,\"revision\":0")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.privateToMe").value(false))
                .andExpect(jsonPath("$.suggestedWalk").value(true))
                .andExpect(jsonPath("$.requestId").doesNotExist());
        mvc.perform(get("/api/calendar").param("month", "2031-09").session(session))
                .andExpect(jsonPath("$.schedules[0].suggestedWalk").value(true));
        // 팀 달력에는 산책 표시도 요청 번호도 보내지 않는다
        mvc.perform(get("/api/teams/calendar").param("month", "2031-09").session(session))
                .andExpect(jsonPath("$.members[0].schedules[0].title").value("20분 리프레시 산책"))
                .andExpect(jsonPath("$.members[0].schedules[0].suggestedWalk").doesNotExist())
                .andExpect(jsonPath("$.members[0].schedules[0].requestId").doesNotExist());
    }

    @Test
    void differentRequestsOrNoRequestIdMakeNewSchedules() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "reqid-new@example.com", "새로", "STUDENT", "SOLO");
        long userId = userIdOf(session);

        assertThat(add(session, "aaaa-1").getResponse().getStatus()).isEqualTo(201);
        assertThat(add(session, "aaaa-2").getResponse().getStatus()).isEqualTo(201);
        assertThat(add(session, null).getResponse().getStatus()).isEqualTo(201);
        assertThat(add(session, null).getResponse().getStatus()).isEqualTo(201);
        assertThat(scheduleRepository.countByUserIdAndScheduleDate(userId, LocalDate.of(2031, 9, 1))).isEqualTo(4);
    }

    @Test
    void anotherPersonsSameRequestIdIsTheirOwn() throws Exception {
        MockHttpSession mine = TestAccounts.surveyed(mvc, "reqid-mine@example.com", "나", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "reqid-other@example.com", "남", "STUDENT", "SOLO");

        MvcResult a = add(mine, "same-number");
        MvcResult b = add(other, "same-number");

        assertThat(a.getResponse().getStatus()).isEqualTo(201);
        assertThat(b.getResponse().getStatus()).isEqualTo(201);
        assertThat(idOf(b)).isNotEqualTo(idOf(a));
        assertThat(scheduleRepository.findById(idOf(b)).orElseThrow().getUserId()).isEqualTo(userIdOf(other));
    }

    @Test
    void oddRequestIdsAreRefused() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "reqid-odd@example.com", "이상", "STUDENT", "SOLO");
        assertThat(add(session, "a".repeat(65)).getResponse().getStatus()).isEqualTo(400);
        assertThat(add(session, "한글번호").getResponse().getStatus()).isEqualTo(400);
        assertThat(add(session, "with space").getResponse().getStatus()).isEqualTo(400);
        assertThat(add(session, "").getResponse().getStatus()).isEqualTo(400);
        assertThat(add(session, "a".repeat(64)).getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    void parallelRepeatsMakeOneSchedule() throws Exception {
        long userId = userIdOf(TestAccounts.surveyed(mvc, "reqid-race@example.com", "겹침", "STUDENT", "SOLO"));
        LocalDate day = LocalDate.of(2031, 10, 10);
        List<Callable<Object>> jobs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            jobs.add(() -> calendarService.createSchedule(userId,
                    new ScheduleInput(day, LocalTime.of(9, 0), null, "겹친 저장", null, false), "race-1"));
        }
        List<Object> results = Together.run(jobs);

        Set<Long> ids = new HashSet<>();
        int created = 0;
        for (Object result : results) {
            assertThat(result).isInstanceOf(CalendarService.Created.class);
            CalendarService.Created done = (CalendarService.Created) result;
            ids.add(done.schedule().getId());
            created += done.created() ? 1 : 0;
        }
        assertThat(ids).hasSize(1);
        assertThat(created).isEqualTo(1);
        assertThat(scheduleRepository.countByUserIdAndScheduleDate(userId, day)).isEqualTo(1);
    }

}
