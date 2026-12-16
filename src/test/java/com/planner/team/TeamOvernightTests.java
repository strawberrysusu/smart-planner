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

        add(nurse, "2026-11-29", "22:00", "07:00", "그저께 밤");
        add(nurse, "2026-11-30", "10:00", "12:00", "전날 낮");
        add(nurse, "2026-11-30", "22:00", "07:00", "나이트");
        add(nurse, "2026-11-30", "23:00", "00:00", "자정에 끝");
        add(nurse, "2026-12-01", "09:00", "10:00", "1일 회의");

        assertThat(teamMonthOf(friend, "2026-12", "간호사")).containsExactly(
                "2026-11-30 22:00~07:00 나이트",
                "2026-12-01 09:00~10:00 1일 회의");
        assertThat(teamMonthOf(friend, "2026-11", "간호사")).containsExactly(
                "2026-11-29 22:00~07:00 그저께 밤",
                "2026-11-30 10:00~12:00 전날 낮",
                "2026-11-30 22:00~07:00 나이트",
                "2026-11-30 23:00~00:00 자정에 끝");
    }

}
