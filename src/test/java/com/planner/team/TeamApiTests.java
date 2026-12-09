package com.planner.team;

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

    // 화면이 보고 있던 팀 번호와 함께 나가기를 보낸다
    private org.springframework.test.web.servlet.ResultActions leave(MockHttpSession session, long teamId)
            throws Exception {
        return mvc.perform(post("/api/teams/leave").session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content("{\"teamId\":" + teamId + "}"));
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
                // 팀장은 이달 날짜에 라벨을 붙이지 않았으므로 라벨 이름이 하나도 가지 않는다 (그달에 쓴 라벨만 보낸다)
                .andExpect(jsonPath("$.members[0].labels.length()").value(0))
                .andExpect(jsonPath("$.members[1].labels.length()").value(1));

        // 팀원이 나가면 팀장만 남고, 나간 사람은 팀 캘린더를 볼 수 없다
        long teamId = teamIdOf(code);
        leave(member, teamId).andExpect(status().isNoContent());
        mvc.perform(get("/api/teams/me").session(leader))
                .andExpect(jsonPath("$.team.members.length()").value(1));
        mvc.perform(get("/api/teams/calendar").param("month", "2026-12").session(member))
                .andExpect(status().isNotFound());

        // 마지막 한 명이 나가면 팀이 사라지고 코드로도 못 들어간다
        leave(leader, teamId).andExpect(status().isNoContent());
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

    // Codex 재현 2번: 화면 1에 X팀을 열어 둔 채, 다른 화면에서 X팀을 나가고 Y팀을 새로 만든 뒤,
    // 화면 1에서 "팀에서 나가기"를 누르면 Y팀에서 나가지고(마지막 1명이라) Y팀이 지워졌다
    @Test
    void leavingFromAnOldScreenDoesNotTouchTheNewTeam() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "team-stale@example.com", "옛화면", "STUDENT", "TEAM");
        long teamX = teamIdOf(createTeam(me, "X팀"));

        // 다른 화면: X팀을 나가고 Y팀을 만든다
        leave(me, teamX).andExpect(status().isNoContent());
        String codeY = createTeam(me, "Y팀");

        // 화면 1(아직 X팀을 보여 줌)의 나가기 → 409, Y팀은 그대로
        leave(me, teamX)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("팀 정보가 바뀌었습니다. 다시 확인해 주세요."));
        mvc.perform(get("/api/teams/me").session(me))
                .andExpect(jsonPath("$.team.name").value("Y팀"));
        MockHttpSession friend = TestAccounts.surveyed(mvc, "team-stale-friend@example.com", "친구", "STUDENT", "TEAM");
        mvc.perform(post("/api/teams/join").session(friend).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + codeY + "\"}"))
                .andExpect(status().isOk());

        // 팀 번호 없이 보낸 나가기(예전 화면)는 400, 아무것도 바뀌지 않는다
        mvc.perform(post("/api/teams/leave").session(me).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/teams/me").session(me))
                .andExpect(jsonPath("$.team.members.length()").value(2));
    }

    // Codex 10번: 마지막 팀원이 나가는 순간에 누가 들어오면, 지워진 팀에 들어간 줄이 남거나 팀원 없는 팀이 남을 수 있었다.
    // 들어가기·나가기가 둘 다 팀 줄을 먼저 잠그므로 차례로 처리된다: 어느 쪽이 먼저든 "팀이 있으면 팀원이 있다"가 지켜진다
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

            Optional<TeamMember> joined = teamMemberRepository.findByUserId(joinerId);
            if (teamRepository.existsById(teamId)) {
                // 들어가기가 먼저: 팀은 남고 새 사람이 팀원이다
                assertThat(joined).isPresent();
                assertThat(joined.get().getTeamId()).isEqualTo(teamId);
                assertThat(teamMemberRepository.countByTeamId(teamId)).isEqualTo(1);
            } else {
                // 나가기가 먼저: 팀이 지워졌고, 들어가기는 "초대 코드를 찾을 수 없습니다"로 끝나서 줄이 없다
                assertThat(joined).isEmpty();
            }
        }
    }

    // Codex 10번: 마지막 두 사람이 동시에 나가면 서로 상대가 아직 남은 것으로 보고 팀을 지우지 않아, 팀원 0명인 팀이 남았다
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

    // 21번 (사용자에게 알린 기본값): 팀원은 내 라벨과 일정(제목·시간)을 본다. 팀에 들어가기 전에 넣은 일정도 보인다.
    // "나만 보기" 일정은 팀원에게 제목 대신 "비공개 일정"과 시간만 보이고, 알림 설정은 팀 캘린더에 아예 실리지 않는다
    @Test
    void teammatesSeePrivateSchedulesOnlyAsBusyTime() throws Exception {
        MockHttpSession leader = TestAccounts.surveyed(mvc, "team-priv-l@example.com", "리더", "STUDENT", "TEAM");
        MockHttpSession member = TestAccounts.surveyed(mvc, "team-priv-m@example.com", "멤버", "STUDENT", "TEAM");
        String code = createTeam(leader, "공유 범위");

        // 팀에 들어가기 전에 넣은 일정 (공유)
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
                .andExpect(jsonPath("$.members[1].schedules[0].title").value("가입 전 일정"))
                .andExpect(jsonPath("$.members[1].schedules[0].privateToMe").value(false))
                .andExpect(jsonPath("$.members[1].schedules[1].title").value("비공개 일정"))
                // 가려진 일정은 일정 번호도 오지 않는다 (번호로 같은 일정을 뒤쫓을 수 없게, 독립 리뷰 D12 a)
                .andExpect(jsonPath("$.members[1].schedules[1].id").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.members[1].schedules[0].id").value(Matchers.notNullValue()))
                .andExpect(jsonPath("$.members[1].schedules[1].startTime").value("10:00"))
                .andExpect(jsonPath("$.members[1].schedules[1].endTime").value("11:00"))
                .andExpect(jsonPath("$.members[1].schedules[1].privateToMe").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(leaderView).doesNotContain("병원 진료").doesNotContain("remindMinutes");

        // 자기 일정은 팀 캘린더에서도 제목이 보인다
        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(member))
                .andExpect(jsonPath("$.members[1].schedules[1].title").value("병원 진료"))
                .andExpect(jsonPath("$.members[1].schedules[1].privateToMe").value(true));
    }

    // 팀 캘린더에는 그달 날짜에 실제로 붙인 라벨만 실린다. 아직 아무 날짜에도 붙이지 않은 라벨(예: 다음 달을 위해 만든 "정신과")이나
    // 다른 달에만 쓴 라벨의 이름은 팀원에게 가지 않는다 (독립 리뷰 D12 b, Codex 3차 1번)
    @Test
    void teammatesGetOnlyTheLabelsUsedThatMonth() throws Exception {
        MockHttpSession leader = TestAccounts.surveyed(mvc, "team-lab-l@example.com", "리더", "STUDENT", "TEAM");
        MockHttpSession member = TestAccounts.surveyed(mvc, "team-lab-m@example.com", "멤버", "STUDENT", "TEAM");
        String code = createTeam(leader, "라벨 범위");
        mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isOk());

        // 멤버가 새 라벨 "정신과"를 만들고 아무 날짜에도 붙이지 않는다
        mvc.perform(post("/api/labels").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"정신과\",\"color\":\"blue\"}"))
                .andExpect(status().isCreated());
        // 멤버의 기본 라벨 두 개: 첫째는 11월에만, 둘째는 12월에만 붙인다
        String memberCal = mvc.perform(get("/api/calendar").param("month", "2030-12").session(member))
                .andReturn().getResponse().getContentAsString();
        long november = ((Number) JsonPath.read(memberCal, "$.labels[0].id")).longValue();
        long december = ((Number) JsonPath.read(memberCal, "$.labels[1].id")).longValue();
        String novemberName = JsonPath.read(memberCal, "$.labels[0].name");
        // previousLabelId 0 = 화면이 본 그 날짜에는 라벨이 없었다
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

        // 리더가 보는 12월: 멤버의 라벨은 12월에 붙인 하나뿐 (두 날짜에 붙여도 한 번), 리더 자신은 붙인 날짜가 없어서 빈 목록
        String decemberView = mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[0].labels.length()").value(0))
                .andExpect(jsonPath("$.members[1].labels.length()").value(1))
                .andExpect(jsonPath("$.members[1].labels[0].id").value(december))
                .andExpect(jsonPath("$.members[1].dayLabels.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        assertThat(decemberView).doesNotContain("정신과").doesNotContain(novemberName);

        // 11월: 11월에 붙인 라벨 하나만
        String novemberView = mvc.perform(get("/api/teams/calendar").param("month", "2030-11").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[1].labels.length()").value(1))
                .andExpect(jsonPath("$.members[1].labels[0].id").value(november))
                .andExpect(jsonPath("$.members[1].labels[0].name").value(novemberName))
                .andReturn().getResponse().getContentAsString();
        assertThat(novemberView).doesNotContain("정신과");

        // 라벨을 하나도 붙이지 않은 달은 라벨 목록이 비어 있다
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
