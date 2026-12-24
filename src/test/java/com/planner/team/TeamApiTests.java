package com.planner.team;

import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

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
import com.planner.support.Together;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class TeamApiTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private TeamMemberRepository teamMemberRepository;

    @Autowired
    private TeamService teamService;

    private String createTeam(MockHttpSession session, String name) throws Exception {
        String body = mvc.perform(post("/api/teams").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.team.inviteCode");
    }

    private long teamIdOf(String inviteCode) {
        return teamRepository.findByInviteCode(inviteCode).orElseThrow().getId();
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private org.springframework.test.web.servlet.ResultActions leave(MockHttpSession session, long teamId)
            throws Exception {
        return mvc.perform(post("/api/teams/leave").session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content("{\"teamId\":" + teamId + "}"));
    }

    @Test
    void leavingAndRejoiningKeepsOneTeamAchievement() throws Exception {
        var leader = TestAccounts.surveyed(mvc, "badge-owner@example.com", "방장", "STUDENT", "TEAM");
        var member = TestAccounts.surveyed(mvc, "badge-member@example.com", "참여자", "STUDENT", "TEAM");
        String code = createTeam(leader, "테스트");
        long id = teamIdOf(code);
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                    .andExpect(status().isOk());
            leave(member, id).andExpect(status().isNoContent());
            mvc.perform(get("/api/spoons").session(member)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.growth.achievements[1].progress").value(1))
                    .andExpect(jsonPath("$.balance").value(0));
        }
    }

    @Test
    void createJoinSeeCalendarAndLeave() throws Exception {
        MockHttpSession leader = TestAccounts.surveyed(mvc, "team-leader@example.com", "팀장", "SHIFT_WORKER", "TEAM");
        MockHttpSession member = TestAccounts.surveyed(mvc, "team-member@example.com", "팀원", "STUDENT", "TEAM");

        mvc.perform(get("/api/teams/me").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.team").value(Matchers.nullValue()));

        String code = createTeam(leader, "우리 팀");
        org.assertj.core.api.Assertions.assertThat(code).matches("[A-HJ-NP-Z2-9]{6}");

        mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inviteCode\":\" " + code.toLowerCase() + " \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.team.name").value("우리 팀"))
                .andExpect(jsonPath("$.team.members.length()").value(2))
                .andExpect(jsonPath("$.team.members[0].nickname").value("팀장"))
                .andExpect(jsonPath("$.team.members[1].nickname").value("팀원"));

        String memberCal = mvc.perform(get("/api/calendar").param("month", "2026-12").session(member))
                .andReturn().getResponse().getContentAsString();
        long memberLabel = ((Number) JsonPath.read(memberCal, "$.labels[0].id")).longValue();
        mvc.perform(put("/api/day-labels/2026-12-15").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"labelId\":" + memberLabel + ",\"previousLabelId\":0}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/schedules").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-15\",\"startTime\":\"13:00\",\"title\":\"조별 과제\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/teams/calendar").param("month", "2026-12").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamId").value(teamIdOf(code)))
                .andExpect(jsonPath("$.teamName").value("우리 팀"))
                .andExpect(jsonPath("$.members.length()").value(2))
                .andExpect(jsonPath("$.members[1].nickname").value("팀원"))
                .andExpect(jsonPath("$.members[1].labels[0].name").value("수업"))
                .andExpect(jsonPath("$.members[1].dayLabels[0].date").value("2026-12-15"))
                .andExpect(jsonPath("$.members[1].schedules[0].title").value("조별 과제"))
                .andExpect(jsonPath("$.members[0].labels.length()").value(0))
                .andExpect(jsonPath("$.members[1].labels.length()").value(1));

        long teamId = teamIdOf(code);
        leave(member, teamId).andExpect(status().isNoContent());
        mvc.perform(get("/api/teams/me").session(leader))
                .andExpect(jsonPath("$.team.members.length()").value(1));
        mvc.perform(get("/api/teams/calendar").param("month", "2026-12").session(member))
                .andExpect(status().isNotFound());

        leave(leader, teamId).andExpect(status().isNoContent());
        mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void onePersonJoinsSeveralTeamsButEachOnlyOnce() throws Exception {
        MockHttpSession a = TestAccounts.surveyed(mvc, "team-one-a@example.com", "가", "STUDENT", "TEAM");
        MockHttpSession b = TestAccounts.surveyed(mvc, "team-one-b@example.com", "나", "STUDENT", "TEAM");
        createTeam(a, "가팀");
        String codeB = createTeam(b, "나팀");

        mvc.perform(post("/api/teams").session(a).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"또\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.team.name").value("또"))
                .andExpect(jsonPath("$.teams.length()").value(2));
        mvc.perform(post("/api/teams/join").session(a).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + codeB + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.team.name").value("나팀"))
                .andExpect(jsonPath("$.teams[2].memberCount").value(2));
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

        teamRepository.delete(teamRepository.findByInviteCode(code).orElseThrow());

        mvc.perform(get("/api/teams/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.team").value(Matchers.nullValue()));
        mvc.perform(get("/api/teams/calendar").param("month", "2026-12").session(session))
                .andExpect(status().isNotFound());
        createTeam(session, "새 팀");
    }

    @Test
    void leavingFromAnOldScreenDoesNotTouchTheNewTeam() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "team-stale@example.com", "옛화면", "STUDENT", "TEAM");
        long teamX = teamIdOf(createTeam(me, "X팀"));

        leave(me, teamX).andExpect(status().isNoContent());
        String codeY = createTeam(me, "Y팀");

        leave(me, teamX)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("팀 정보가 바뀌었습니다. 다시 확인해 주세요."));
        mvc.perform(get("/api/teams/me").session(me))
                .andExpect(jsonPath("$.team.name").value("Y팀"));
        MockHttpSession friend = TestAccounts.surveyed(mvc, "team-stale-friend@example.com", "친구", "STUDENT", "TEAM");
        mvc.perform(post("/api/teams/join").session(friend).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + codeY + "\"}"))
                .andExpect(status().isOk());

        mvc.perform(post("/api/teams/leave").session(me).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/teams/me").session(me))
                .andExpect(jsonPath("$.team.members.length()").value(2));
    }

    @Test
    void lastMemberLeavingWhileSomeoneJoinsLeavesNoBrokenRows() throws Exception {
        for (int round = 0; round < 15; round++) {
            MockHttpSession last = TestAccounts.surveyed(mvc, "team-race-l" + round + "@example.com", "마지막" + round,
                    "STUDENT", "TEAM");
            MockHttpSession joiner = TestAccounts.surveyed(mvc, "team-race-j" + round + "@example.com", "새로" + round,
                    "STUDENT", "TEAM");
            long lastId = userIdOf(last);
            long joinerId = userIdOf(joiner);
            String code = createTeam(last, "경합" + round);
            long teamId = teamIdOf(code);

            Together.run(List.of(
                    () -> {
                        teamService.leave(lastId, teamId);
                        return null;
                    },
                    () -> teamService.join(joinerId, code)));

            Optional<TeamMember> joined = teamMemberRepository.findFirstByUserIdOrderByJoinedAtAscIdAsc(joinerId);
            if (teamRepository.existsById(teamId)) {
                assertThat(joined).isPresent();
                assertThat(joined.get().getTeamId()).isEqualTo(teamId);
                assertThat(teamMemberRepository.countByTeamId(teamId)).isEqualTo(1);
            } else {
                assertThat(joined).isEmpty();
            }
        }
    }

    @Test
    void lastTwoMembersLeavingAtOnceDeleteTheTeam() throws Exception {
        for (int round = 0; round < 15; round++) {
            MockHttpSession a = TestAccounts.surveyed(mvc, "team-two-a" + round + "@example.com", "가" + round,
                    "STUDENT", "TEAM");
            MockHttpSession b = TestAccounts.surveyed(mvc, "team-two-b" + round + "@example.com", "나" + round,
                    "STUDENT", "TEAM");
            long aId = userIdOf(a);
            long bId = userIdOf(b);
            String code = createTeam(a, "둘" + round);
            long teamId = teamIdOf(code);
            teamService.join(bId, code);

            List<Object> results = Together.run(List.of(
                    () -> {
                        teamService.leave(aId, teamId);
                        return "ok";
                    },
                    () -> {
                        teamService.leave(bId, teamId);
                        return "ok";
                    }));

            assertThat(results).containsExactly("ok", "ok");
            assertThat(teamRepository.existsById(teamId)).isFalse();
            assertThat(teamMemberRepository.countByTeamId(teamId)).isZero();
        }
    }

    @Test
    void teamCalendarHidesPrivateSchedulesFromOwnerAndTeammates() throws Exception {
        MockHttpSession leader = TestAccounts.surveyed(mvc, "team-priv-l@example.com", "리더", "STUDENT", "TEAM");
        MockHttpSession member = TestAccounts.surveyed(mvc, "team-priv-m@example.com", "멤버", "STUDENT", "TEAM");
        String code = createTeam(leader, "공유 범위");

        mvc.perform(post("/api/schedules").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-16\",\"startTime\":\"08:00\",\"title\":\"가입 전 일정\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/schedules").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-16\",\"startTime\":\"10:00\",\"endTime\":\"11:00\","
                                + "\"title\":\"병원 진료\",\"remindMinutes\":30,\"privateToMe\":true}"))
                .andExpect(status().isCreated());

        String leaderView = mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[1].nickname").value("멤버"))
                .andExpect(jsonPath("$.members[1].schedules.length()").value(1))
                .andExpect(jsonPath("$.members[1].schedules[0].title").value("가입 전 일정"))
                .andExpect(jsonPath("$.members[1].schedules[0].privateToMe").value(false))
                .andExpect(jsonPath("$.members[1].schedules[0].id").value(Matchers.notNullValue()))
                .andReturn().getResponse().getContentAsString();
        assertThat(leaderView).doesNotContain("병원 진료").doesNotContain("remindMinutes");

        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(member))
                .andExpect(jsonPath("$.members[1].schedules.length()").value(1))
                .andExpect(jsonPath("$.members[1].schedules[0].title").value("가입 전 일정"));
    }

    @Test
    void teammatesGetOnlyTheLabelsUsedThatMonth() throws Exception {
        MockHttpSession leader = TestAccounts.surveyed(mvc, "team-lab-l@example.com", "리더", "STUDENT", "TEAM");
        MockHttpSession member = TestAccounts.surveyed(mvc, "team-lab-m@example.com", "멤버", "STUDENT", "TEAM");
        String code = createTeam(leader, "라벨 범위");
        mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isOk());

        mvc.perform(post("/api/labels").session(member).headers(settingsHeaders(mvc, member)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"정신과\",\"color\":\"blue\"}"))
                .andExpect(status().isCreated());
        String memberCal = mvc.perform(get("/api/calendar").param("month", "2030-12").session(member))
                .andReturn().getResponse().getContentAsString();
        long november = ((Number) JsonPath.read(memberCal, "$.labels[0].id")).longValue();
        long december = ((Number) JsonPath.read(memberCal, "$.labels[1].id")).longValue();
        String novemberName = JsonPath.read(memberCal, "$.labels[0].name");
        mvc.perform(put("/api/day-labels/2030-11-20").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"labelId\":" + november + ",\"previousLabelId\":0}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/day-labels/2030-12-05").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"labelId\":" + december + ",\"previousLabelId\":0}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/day-labels/2030-12-06").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"labelId\":" + december + ",\"previousLabelId\":0}"))
                .andExpect(status().isOk());

        String decemberView = mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[0].labels.length()").value(0))
                .andExpect(jsonPath("$.members[1].labels.length()").value(1))
                .andExpect(jsonPath("$.members[1].labels[0].id").value(december))
                .andExpect(jsonPath("$.members[1].dayLabels.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        assertThat(decemberView).doesNotContain("정신과").doesNotContain(novemberName);

        String novemberView = mvc.perform(get("/api/teams/calendar").param("month", "2030-11").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[1].labels.length()").value(1))
                .andExpect(jsonPath("$.members[1].labels[0].id").value(november))
                .andExpect(jsonPath("$.members[1].labels[0].name").value(novemberName))
                .andReturn().getResponse().getContentAsString();
        assertThat(novemberView).doesNotContain("정신과");

        mvc.perform(get("/api/teams/calendar").param("month", "2031-01").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[0].labels.length()").value(0))
                .andExpect(jsonPath("$.members[1].labels.length()").value(0));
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
