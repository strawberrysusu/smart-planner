package com.planner.calendar;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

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
class OvernightMonthTests {

    @Autowired
    private MockMvc mvc;

    private void add(MockHttpSession session, String date, String start, String end, String title) throws Exception {
        String endPart = end == null ? "" : ",\"endTime\":\"" + end + "\"";
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"" + date + "\",\"startTime\":\"" + start + "\"" + endPart
                                + ",\"title\":\"" + title + "\"}"))
                .andExpect(status().isCreated());
    }

    private List<String> monthOf(MockHttpSession session, String month) throws Exception {
        String body = mvc.perform(get("/api/calendar").param("month", month).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> schedules = JsonPath.read(body, "$.schedules");
        return schedules.stream()
                .map(s -> s.get("date") + " " + s.get("startTime") + "~" + s.get("endTime") + " " + s.get("title"))
                .toList();
    }

    @Test
    void lastNightOfThePreviousMonthComesWithTheMonth() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "night-month@example.com", "야간", "SHIFT_WORKER", "SOLO");
        add(session, "2026-11-29", "22:00", "07:00", "그저께 밤");
        add(session, "2026-11-30", "10:00", "12:00", "전날 낮");
        add(session, "2026-11-30", "21:00", null, "끝 없음");
        add(session, "2026-11-30", "22:00", "07:00", "나이트");
        add(session, "2026-11-30", "23:00", "00:00", "자정에 끝");
        add(session, "2026-12-01", "09:00", "10:00", "1일 회의");
        add(session, "2026-12-31", "22:00", "07:00", "해넘이 근무");

        assertThat(monthOf(session, "2026-12")).containsExactly(
                "2026-11-30 22:00~07:00 나이트",
                "2026-12-01 09:00~10:00 1일 회의",
                "2026-12-31 22:00~07:00 해넘이 근무");
        assertThat(monthOf(session, "2027-01")).containsExactly("2026-12-31 22:00~07:00 해넘이 근무");
        assertThat(monthOf(session, "2026-11")).containsExactly(
                "2026-11-29 22:00~07:00 그저께 밤",
                "2026-11-30 10:00~12:00 전날 낮",
                "2026-11-30 21:00~null 끝 없음",
                "2026-11-30 22:00~07:00 나이트",
                "2026-11-30 23:00~00:00 자정에 끝");
    }

    @Test
    void shortAndLeapFebruaryNightsComeWithMarch() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "night-feb@example.com", "이월", "SHIFT_WORKER", "SOLO");
        add(session, "2027-02-28", "22:00", "06:00", "2월 마지막 밤");
        add(session, "2028-02-28", "22:00", "06:00", "윤년 28일 밤");
        add(session, "2028-02-29", "23:30", "05:00", "윤년 29일 밤");

        assertThat(monthOf(session, "2027-03")).containsExactly("2027-02-28 22:00~06:00 2월 마지막 밤");
        assertThat(monthOf(session, "2028-03")).containsExactly("2028-02-29 23:30~05:00 윤년 29일 밤");
    }

    @Test
    void someoneElsesNightDoesNotComeIn() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "night-owner@example.com", "주인", "SHIFT_WORKER", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "night-other@example.com", "남", "SHIFT_WORKER", "SOLO");
        add(owner, "2026-09-30", "22:00", "07:00", "주인의 밤");

        assertThat(monthOf(owner, "2026-10")).containsExactly("2026-09-30 22:00~07:00 주인의 밤");
        assertThat(monthOf(other, "2026-10")).isEmpty();
    }

    @Test
    void implicitOvernightEndMustStayWithinSupportedYears() throws Exception {
        var session = TestAccounts.surveyed(mvc, "night-limit@example.com", "연말", "SHIFT_WORKER", "SOLO");
        add(session, "2999-12-30", "22:00", "07:00", "마지막 야간");
        add(session, "2999-12-31", "22:00", "23:00", "당일 종료");
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"date":"2999-12-31","startTime":"22:00","endTime":"07:00","title":"연도 초과"}
                                """))
                .andExpect(status().isBadRequest());
    }
}
