package com.planner.calendar;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

// 독립 리뷰 C3: "일정 추가"의 답을 받지 못하면(20초 멈춤, 연결 끊김, 저장 중 다른 메뉴로 감) 화면은 실패로 보이는데
// 서버에는 저장돼 있어서, 다시 누르면 같은 일정이 두 개 생겼다.
// 이제 화면은 "일정 추가" 한 번마다 요청 번호(requestId)를 붙이고, 같은 내용을 다시 보낼 때 같은 번호를 쓴다.
// 서버는 같은 회원의 같은 번호면 새로 만들지 않고 먼저 만든 일정을 돌려준다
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
    void differentRequestsOrNoRequestIdMakeNewSchedules() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "reqid-new@example.com", "새로", "STUDENT", "SOLO");
        long userId = userIdOf(session);

        assertThat(add(session, "aaaa-1").getResponse().getStatus()).isEqualTo(201);
        assertThat(add(session, "aaaa-2").getResponse().getStatus()).isEqualTo(201);
        // 요청 번호를 보내지 않는 화면(예전 화면, 다른 도구)은 예전처럼 보낼 때마다 새로 만든다
        assertThat(add(session, null).getResponse().getStatus()).isEqualTo(201);
        assertThat(add(session, null).getResponse().getStatus()).isEqualTo(201);
        assertThat(scheduleRepository.countByUserIdAndScheduleDate(userId, LocalDate.of(2031, 9, 1))).isEqualTo(4);
    }

    // 요청 번호는 회원마다 따로 센다. 남이 같은 번호를 보내도 내 일정이 돌아가지 않는다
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

    // 같은 번호가 같은 순간에 열 번 와도(화면이 다시 보내기를 겹쳐 보냄) 일정은 하나만 생기고, 모두 그 일정을 받는다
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
