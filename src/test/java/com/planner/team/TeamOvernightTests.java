package com.planner.team;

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

// 팀 캘린더도 개인 캘린더(OvernightMonthTests)와 같이, 지난달 마지막 날 밤에 시작해서 이달 1일 새벽까지 이어지는
// 일정을 그 달 치에 같이 보낸다 (독립 리뷰 E6). 화면은 1일에 "(전날부터) ~ 07:00"으로 그린다.
// 지난달 마지막 날의 다른 일정(자정을 넘지 않는 것, 0시에 끝나는 것)은 오지 않는다
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class TeamOvernightTests {

    @Autowired
    private MockMvc mvc;

    private void add(MockHttpSession session, String date, String start, String end, String title) throws Exception {
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"" + date + "\",\"startTime\":\"" + start + "\",\"endTime\":\"" + end
                                + "\",\"title\":\"" + title + "\"}"))
                .andExpect(status().isCreated());
    }

    // 팀 달력 한 달 치에서 한 팀원의 일정을 "날짜 시작~끝 제목" 글자로
    private List<String> teamMonthOf(MockHttpSession viewer, String month, String nickname) throws Exception {
        String body = mvc.perform(get("/api/teams/calendar").param("month", month).session(viewer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> schedules = JsonPath.read(body,
                "$.members[?(@.nickname == '" + nickname + "')].schedules[*]");
        return schedules.stream()
                .map(s -> s.get("date") + " " + s.get("startTime") + "~" + s.get("endTime") + " " + s.get("title"))
                .toList();
    }

    @Test
    void lastNightOfThePreviousMonthComesWithTheTeamMonth() throws Exception {
        MockHttpSession nurse = TestAccounts.surveyed(mvc, "team-night-a@example.com", "간호사", "SHIFT_WORKER", "TEAM");
        MockHttpSession friend = TestAccounts.surveyed(mvc, "team-night-b@example.com", "친구", "STUDENT", "TEAM");
        String body = mvc.perform(post("/api/teams").session(nurse).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"밤샘 팀\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(body, "$.team.inviteCode");
        mvc.perform(post("/api/teams/join").session(friend).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isOk());

        add(nurse, "2026-11-29", "22:00", "07:00", "그저께 밤"); // 이틀 전에 시작: 12월에 오지 않는다
        add(nurse, "2026-11-30", "10:00", "12:00", "전날 낮"); // 자정을 넘지 않는다
        add(nurse, "2026-11-30", "22:00", "07:00", "나이트"); // 12월 1일 07:00 까지
        add(nurse, "2026-11-30", "23:00", "00:00", "자정에 끝"); // 0시에 끝나서 1일로 넘어가지 않는다
        add(nurse, "2026-12-01", "09:00", "10:00", "1일 회의");

        // 팀원이 보는 12월 팀 달력: 11월 30일 밤의 나이트가 같이 온다
        assertThat(teamMonthOf(friend, "2026-12", "간호사")).containsExactly(
                "2026-11-30 22:00~07:00 나이트",
                "2026-12-01 09:00~10:00 1일 회의");
        // 11월 치는 예전과 같다 (11월 것만)
        assertThat(teamMonthOf(friend, "2026-11", "간호사")).containsExactly(
                "2026-11-29 22:00~07:00 그저께 밤",
                "2026-11-30 10:00~12:00 전날 낮",
                "2026-11-30 22:00~07:00 나이트",
                "2026-11-30 23:00~00:00 자정에 끝");
    }

}
