package com.planner.calendar;

import static com.planner.support.TestAccounts.HEADER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class CalendarApiTests {

    @Autowired
    private MockMvc mvc;

    // 이 세션 회원의 첫 번째 라벨 번호
    private long firstLabelId(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.labels[0].id")).longValue();
    }

    private long secondLabelId(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.labels[1].id")).longValue();
    }

    @Test
    void setChangeAndClearDayLabel() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-label@example.com", "라벨", "SHIFT_WORKER", "SOLO");
        long day = firstLabelId(session);
        long night = secondLabelId(session);

        mvc.perform(put("/api/day-labels/2026-12-09").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"labelId\":" + day + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-12-09"))
                .andExpect(jsonPath("$.labelId").value(day));

        // 같은 날짜에 다시 붙이면 바뀐다 (줄이 두 개가 되지 않는다)
        mvc.perform(put("/api/day-labels/2026-12-09").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"labelId\":" + night + "}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.dayLabels.length()").value(1))
                .andExpect(jsonPath("$.dayLabels[0].labelId").value(night));

        // 다른 달에는 보이지 않는다
        mvc.perform(get("/api/calendar").param("month", "2027-01").session(session))
                .andExpect(jsonPath("$.dayLabels.length()").value(0));

        mvc.perform(delete("/api/day-labels/2026-12-09").session(session).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.dayLabels.length()").value(0));
    }

    @Test
    void cannotUseSomeoneElsesLabel() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "cal-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "cal-other@example.com", "남", "STUDENT", "SOLO");
        long ownersLabel = firstLabelId(owner);

        mvc.perform(put("/api/day-labels/2026-12-10").session(other).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"labelId\":" + ownersLabel + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("라벨을 다시 골라 주세요."));
    }

    @Test
    void rejectsBadDatesAndMonths() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-bad@example.com", "날짜", "STUDENT", "SOLO");
        long label = firstLabelId(session);

        mvc.perform(get("/api/calendar").param("month", "2026-13").session(session))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/calendar").session(session))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/day-labels/2026-02-30").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"labelId\":" + label + "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createUpdateAndDeleteSchedule() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-sched@example.com", "일정", "OFFICE_WORKER", "SOLO");

        String created = mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"14:00\",\"endTime\":\"15:30\",\"title\":\"  치과  \"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("치과"))
                .andExpect(jsonPath("$.startTime").value("14:00"))
                .andExpect(jsonPath("$.endTime").value("15:30"))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();

        // 끝나는 시각 없이도 만들 수 있다
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"09:00\",\"endTime\":\"\",\"title\":\"회의\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.endTime").value(Matchers.nullValue()));

        // 한 달 치를 읽으면 시작 시각 순서로 나온다
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.schedules.length()").value(2))
                .andExpect(jsonPath("$.schedules[0].title").value("회의"))
                .andExpect(jsonPath("$.schedules[1].title").value("치과"));

        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-10\",\"startTime\":\"10:00\",\"title\":\"치과 (바꿈)\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-12-10"))
                .andExpect(jsonPath("$.endTime").value(Matchers.nullValue()));

        mvc.perform(delete("/api/schedules/" + id).session(session).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.schedules.length()").value(1));
    }

    @Test
    void rejectsBadSchedules() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-sched-bad@example.com", "검사", "STUDENT", "SOLO");
        String[][] cases = {
                { "{\"date\":\"2026-12-09\",\"startTime\":\"\",\"title\":\"a\"}", "시작 시각을 입력해 주세요." },
                { "{\"date\":\"2026-12-09\",\"startTime\":\"25:00\",\"title\":\"a\"}", "시작 시각을 입력해 주세요." },
                { "{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"endTime\":\"10:00\",\"title\":\"a\"}",
                        "끝나는 시각은 시작 시각과 달라야 합니다." },
                { "{\"date\":\"+10000-01-01\",\"startTime\":\"10:00\",\"title\":\"a\"}", "날짜가 올바르지 않습니다." },
                { "{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"title\":\"   \"}", "일정 제목을 입력해 주세요." },
                { "{\"date\":\"12/09\",\"startTime\":\"10:00\",\"title\":\"a\"}", "날짜가 올바르지 않습니다." },
                { "{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"title\":\"" + "가".repeat(51) + "\"}",
                        "일정 제목은 50자 이하여야 합니다." },
        };
        for (String[] c : cases) {
            mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON).content(c[0]))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(c[1]));
        }
    }

    @Test
    void reminderChoices() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-remind@example.com", "알림", "STUDENT", "SOLO");

        // 정해 둔 값(5, 10, 30, 60, 1440)이 아니면 400
        for (String bad : new String[] { "0", "7", "-10", "100000" }) {
            mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"title\":\"a\",\"remindMinutes\":" + bad + "}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("알림 시각을 다시 골라 주세요."));
        }

        String created = mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"title\":\"발표\",\"remindMinutes\":1440}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.remindMinutes").value(1440))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();

        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.schedules[0].remindMinutes").value(1440));

        // 고칠 때 remindMinutes 를 빼고 보내면 알림이 꺼진다
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"title\":\"발표\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remindMinutes").value(Matchers.nullValue()));
    }

    @Test
    void overnightScheduleIsAllowed() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-night@example.com", "야간", "SHIFT_WORKER", "SOLO");

        // 끝나는 시각이 시작보다 이르면 다음 날에 끝나는 일정이다
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"22:00\",\"endTime\":\"07:00\",\"title\":\"나이트 근무\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startTime").value("22:00"))
                .andExpect(jsonPath("$.endTime").value("07:00"));
    }

    @Test
    void rejectsYearsOutOfRange() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-year@example.com", "연도", "STUDENT", "SOLO");

        mvc.perform(get("/api/calendar").param("month", "3000-01").session(session))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/day-labels/+10000-01-01").session(session).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cannotTouchSomeoneElsesSchedule() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "cal-s-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "cal-s-other@example.com", "남", "STUDENT", "SOLO");

        String created = mvc.perform(post("/api/schedules").session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"14:00\",\"title\":\"비밀\"}"))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();

        mvc.perform(put("/api/schedules/" + id).session(other).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"14:00\",\"title\":\"바꿈\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/schedules/" + id).session(other).header(HEADER, "fetch"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(other))
                .andExpect(jsonPath("$.schedules.length()").value(0));
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(owner))
                .andExpect(jsonPath("$.schedules[0].title").value("비밀"));
    }

    @Test
    void writeRequestsNeedHeaderAndLogin() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-guard@example.com", "문지기", "STUDENT", "SOLO");

        mvc.perform(delete("/api/day-labels/2026-12-09").session(session))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/calendar").param("month", "2026-12"))
                .andExpect(status().isUnauthorized());
    }

}
