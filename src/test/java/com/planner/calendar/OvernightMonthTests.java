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

// 밤을 넘기는 일정(끝 시각이 시작보다 이름, 예: 나이트 근무 22:00 ~ 07:00)은 다음 날 새벽까지 이어진다 (독립 리뷰 E6).
// 예전에는 시작한 날에만 보여서, 다음 날을 열면 새벽에 일하는 중인데도 아무것도 없었다. 달이 바뀌는 날은 더 심했다:
// 11월 30일 밤에 시작한 근무는 12월 달력에 아예 오지 않았다.
// 이제 한 달 치를 읽으면 그 달의 일정에 더해, 지난달 마지막 날에 시작해서 이달 1일 새벽까지 이어지는 일정도 같이 온다
// (화면이 1일에 "(전날부터) ~ 07:00"을 그린다). 달 안의 다음 날은 화면이 같은 목록에서 찾아 그린다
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

    // 한 달 치 일정을 "날짜 시작~끝 제목" 글자로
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
        add(session, "2026-11-29", "22:00", "07:00", "그저께 밤"); // 이틀 전에 시작: 1일까지 오지 않는다
        add(session, "2026-11-30", "10:00", "12:00", "전날 낮"); // 자정을 넘지 않는다
        add(session, "2026-11-30", "21:00", null, "끝 없음"); // 끝 시각이 없다
        add(session, "2026-11-30", "22:00", "07:00", "나이트"); // 12월 1일 07:00 까지
        add(session, "2026-11-30", "23:00", "00:00", "자정에 끝"); // 0시에 끝나서 1일로 넘어가지 않는다
        add(session, "2026-12-01", "09:00", "10:00", "1일 회의");
        add(session, "2026-12-31", "22:00", "07:00", "해넘이 근무");

        assertThat(monthOf(session, "2026-12")).containsExactly(
                "2026-11-30 22:00~07:00 나이트",
                "2026-12-01 09:00~10:00 1일 회의",
                "2026-12-31 22:00~07:00 해넘이 근무");
        // 해가 바뀌어도 같다: 1월에는 12월 31일 밤의 일정이 온다
        assertThat(monthOf(session, "2027-01")).containsExactly("2026-12-31 22:00~07:00 해넘이 근무");
        // 11월 치는 예전과 같다 (10월 31일 밤에 시작한 일정이 없으니 11월 것만)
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
        add(session, "2028-02-28", "22:00", "06:00", "윤년 28일 밤"); // 2028년은 29일이 있어서 3월로 넘어가지 않는다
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

}
