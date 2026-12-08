package com.planner.team;

import static com.planner.support.TestAccounts.HEADER;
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
class TeamApiTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TeamRepository teamRepository;

    private String createTeam(MockHttpSession session, String name) throws Exception {
        String body = mvc.perform(post("/api/teams").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.team.inviteCode");
    }

    @Test
    void createJoinSeeCalendarAndLeave() throws Exception {
        MockHttpSession leader = TestAccounts.surveyed(mvc, "team-leader@example.com", "팀장", "SHIFT_WORKER", "TEAM");
        MockHttpSession member = TestAccounts.surveyed(mvc, "team-member@example.com", "팀원", "STUDENT", "TEAM");

        // 처음에는 팀이 없다
        mvc.perform(get("/api/teams/me").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.team").value(Matchers.nullValue()));

        String code = createTeam(leader, "우리 팀");
        org.assertj.core.api.Assertions.assertThat(code).matches("[A-HJ-NP-Z2-9]{6}");

        // 소문자와 빈칸이 섞여도 같은 코드로 본다
        mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inviteCode\":\" " + code.toLowerCase() + " \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.team.name").value("우리 팀"))
                .andExpect(jsonPath("$.team.members.length()").value(2))
                .andExpect(jsonPath("$.team.members[0].nickname").value("팀장"))
                .andExpect(jsonPath("$.team.members[1].nickname").value("팀원"));

        // 팀원이 날짜 라벨을 붙이면 팀장의 팀 캘린더에 보인다
        String memberCal = mvc.perform(get("/api/calendar").param("month", "2026-12").session(member))
                .andReturn().getResponse().getContentAsString();
        long memberLabel = ((Number) JsonPath.read(memberCal, "$.labels[0].id")).longValue();
        mvc.perform(put("/api/day-labels/2026-12-15").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"labelId\":" + memberLabel + "}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/schedules").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-15\",\"startTime\":\"13:00\",\"title\":\"조별 과제\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/teams/calendar").param("month", "2026-12").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members.length()").value(2))
                .andExpect(jsonPath("$.members[1].nickname").value("팀원"))
                .andExpect(jsonPath("$.members[1].labels[0].name").value("수업"))
                .andExpect(jsonPath("$.members[1].dayLabels[0].date").value("2026-12-15"))
                .andExpect(jsonPath("$.members[1].schedules[0].title").value("조별 과제"))
                .andExpect(jsonPath("$.members[0].labels[0].name").value("데이"));

        // 팀원이 나가면 팀장만 남고, 나간 사람은 팀 캘린더를 볼 수 없다
        mvc.perform(post("/api/teams/leave").session(member).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/teams/me").session(leader))
                .andExpect(jsonPath("$.team.members.length()").value(1));
        mvc.perform(get("/api/teams/calendar").param("month", "2026-12").session(member))
                .andExpect(status().isNotFound());

        // 마지막 한 명이 나가면 팀이 사라지고 코드로도 못 들어간다
        mvc.perform(post("/api/teams/leave").session(leader).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void onePersonOneTeam() throws Exception {
        MockHttpSession a = TestAccounts.surveyed(mvc, "team-one-a@example.com", "가", "STUDENT", "TEAM");
        MockHttpSession b = TestAccounts.surveyed(mvc, "team-one-b@example.com", "나", "STUDENT", "TEAM");
        createTeam(a, "가팀");
        String codeB = createTeam(b, "나팀");

        mvc.perform(post("/api/teams").session(a).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"또\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/teams/join").session(a).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + codeB + "\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void outsiderCannotSeeTeam() throws Exception {
        MockHttpSession insider = TestAccounts.surveyed(mvc, "team-in@example.com", "안", "STUDENT", "TEAM");
        MockHttpSession outsider = TestAccounts.surveyed(mvc, "team-out@example.com", "밖", "STUDENT", "SOLO");
        createTeam(insider, "비밀 팀");

        mvc.perform(get("/api/teams/calendar").param("month", "2026-12").session(outsider))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/teams/me").session(outsider))
                .andExpect(jsonPath("$.team").value(Matchers.nullValue()));
    }

    @Test
    void membershipOfDeletedTeamCountsAsNoTeam() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "team-orphan@example.com", "고아", "STUDENT", "TEAM");
        String code = createTeam(session, "사라질 팀");

        // 마지막 팀원이 나가며 팀이 지워지는 순간에 누가 들어온 것처럼, 팀원 줄만 남기고 팀을 지운다
        teamRepository.delete(teamRepository.findByInviteCode(code).orElseThrow());

        mvc.perform(get("/api/teams/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.team").value(Matchers.nullValue()));
        mvc.perform(get("/api/teams/calendar").param("month", "2026-12").session(session))
                .andExpect(status().isNotFound());
        // 남은 줄이 지워졌으므로 새 팀을 다시 만들 수 있다
        createTeam(session, "새 팀");
    }

    @Test
    void rejectsBadInput() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "team-bad@example.com", "검사", "STUDENT", "TEAM");

        mvc.perform(post("/api/teams").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"   \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/teams").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + "가".repeat(21) + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/teams/join").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/teams/join").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"ZZZZZZ\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("초대 코드를 찾을 수 없습니다."));
    }

}
