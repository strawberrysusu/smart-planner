package com.planner.team;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.LongStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.planner.account.AccountDeletionService;
import com.planner.auth.LoginSession;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

import tools.jackson.databind.json.JsonMapper;

// 한 사람이 여러 팀에 있을 때 팀끼리 자료가 섞이지 않는지 본다. 나는 친구 팀과 회사 팀에 함께 들어가 있다.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ManyTeamsTests {

    @Autowired MockMvc mvc;
    @Autowired JsonMapper mapper;
    @Autowired JdbcTemplate db;
    @Autowired TeamService teamService;
    @Autowired TeamMemberRepository members;
    @Autowired AccountDeletionService deletions;

    private MockHttpSession me, friend, worker;
    private Team friends, company;

    private MockHttpSession person(String name) throws Exception {
        return TestAccounts.surveyed(mvc, UUID.randomUUID() + "@example.com", name, "STUDENT", "TEAM");
    }

    private static long id(MockHttpSession who) {
        return (Long) who.getAttribute(LoginSession.USER_ID);
    }

    @BeforeEach
    void twoTeams() throws Exception {
        me = person("나");
        friend = person("친구");
        worker = person("동료");
        friends = teamService.create(id(friend), "친구 팀");
        company = teamService.create(id(worker), "회사 팀");
        teamService.join(id(me), friends.getInviteCode());
        teamService.join(id(me), company.getInviteCode());
    }

    private DocumentContext call(MockHttpSession who, MockHttpServletRequestBuilder request, Object body, int expected)
            throws Exception {
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body));
        }
        String text = mvc.perform(request.session(who).header(HEADER, "fetch")).andExpect(status().is(expected))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return text.isEmpty() ? null : JsonPath.parse(text);
    }

    private static Map<String, Object> event(String title, String date, boolean privateToMe, Long... teams) {
        Map<String, Object> body = new HashMap<>();
        body.put("title", title);
        body.put("date", date);
        body.put("endDate", date);
        body.put("startTime", "10:00");
        body.put("endTime", "11:00");
        body.put("privateToMe", privateToMe);
        body.put("teamIds", Arrays.asList(teams));
        return body;
    }

    private DocumentContext add(MockHttpSession who, String title, Long... teams) throws Exception {
        return call(who, post("/api/schedules"), event(title, "2031-05-10", false, teams), 201);
    }

    private static long idOf(DocumentContext body) {
        return body.read("$.id", Long.class);
    }

    private List<Long> teamIdsOf(MockHttpSession who, long schedule) throws Exception {
        List<List<Number>> found = call(who, get("/api/calendar").param("month", "2031-05"), null, 200)
                .read("$.schedules[?(@.id == " + schedule + ")].teamIds");
        return found.get(0).stream().map(Number::longValue).toList();
    }

    private boolean hidden(MockHttpSession who, long schedule) throws Exception {
        List<Boolean> found = call(who, get("/api/calendar").param("month", "2031-05"), null, 200)
                .read("$.schedules[?(@.id == " + schedule + ")].privateToMe");
        return found.get(0);
    }

    private DocumentContext month(MockHttpSession who, Team team) throws Exception {
        return call(who, get("/api/teams/calendar").param("month", "2031-05")
                .param("teamId", team.getId().toString()), null, 200);
    }

    private List<String> shown(MockHttpSession who, Team team) throws Exception {
        return month(who, team).read("$.members[*].schedules[*].title");
    }

    private List<String> searched(MockHttpSession who, Team team, String term) throws Exception {
        return call(who, get("/api/calendar/search").param("scope", "team").param("q", term)
                .param("teamId", team.getId().toString()), null, 200).read("$.items[*].title");
    }

    private void leave(MockHttpSession who, Team team) throws Exception {
        call(who, post("/api/teams/leave"), Map.of("teamId", team.getId()), 204);
    }

    // --- 팀 목록과 전환 ---

    @Test
    void theListShowsEveryTeamAndTheChosenOneIsReturned() throws Exception {
        var first = call(me, get("/api/teams/me"), null, 200);
        assertThat(first.<List<String>>read("$.teams[*].name")).containsExactly("친구 팀", "회사 팀");
        assertThat(first.<List<Integer>>read("$.teams[*].memberCount")).containsExactly(2, 2);
        assertThat(first.<String>read("$.team.name")).isEqualTo("친구 팀");

        var second = call(me, get("/api/teams/me").param("teamId", company.getId().toString()), null, 200);
        assertThat(second.<String>read("$.team.name")).isEqualTo("회사 팀");
        assertThat(second.<String>read("$.team.inviteCode")).isEqualTo(company.getInviteCode());
        assertThat(second.<List<String>>read("$.team.members[*].nickname")).containsExactly("동료", "나");
    }

    @Test
    void someoneElsesTeamIsNeverShownEvenWhenItsNumberIsSent() throws Exception {
        add(worker, "회사 비밀", company.getId());
        var mine = call(friend, get("/api/teams/me").param("teamId", company.getId().toString()), null, 200);
        assertThat(mine.jsonString()).contains("친구 팀").doesNotContain("회사 팀", company.getInviteCode());
        call(friend, get("/api/teams/calendar").param("month", "2031-05").param("teamId", company.getId().toString()),
                null, 404);
        assertThat(searched(friend, company, "회사")).isEmpty();
        call(friend, get("/api/teams/" + company.getId() + "/memo"), null, 403);
        call(friend, get("/api/calendar/collab/members").param("teamId", company.getId().toString()), null, 200)
                .read("$", List.class).forEach(row -> assertThat(row.toString()).doesNotContain("동료"));
        call(friend, post("/api/calendar/collab/slots"), Map.of("teamId", company.getId(), "date", "2031-05-10",
                "memberIds", List.of(id(worker))), 404);
    }

    @Test
    void theSameTeamCannotBeJoinedTwiceEvenAtTheSameMoment() throws Exception {
        call(me, post("/api/teams/join"), Map.of("inviteCode", company.getInviteCode()), 409);
        MockHttpSession late = person("늦음");
        Together.run(List.of(() -> teamService.join(id(late), company.getInviteCode()),
                () -> teamService.join(id(late), company.getInviteCode()),
                () -> teamService.join(id(late), friends.getInviteCode())));
        assertThat(members.findByUserIdOrderByJoinedAtAscIdAsc(id(late))).extracting(TeamMember::getTeamId)
                .containsExactlyInAnyOrder(company.getId(), friends.getId());
    }

    @Test
    void tenTeamsIsTheLimit() throws Exception {
        MockHttpSession busy = person("바쁨");
        for (int i = 0; i < TeamService.MAX_TEAMS - 1; i++) {
            teamService.create(id(busy), "팀" + i);
        }
        Together.run(List.of(() -> teamService.create(id(busy), "열째"), () -> teamService.create(id(busy), "열째 또"),
                () -> teamService.join(id(busy), company.getInviteCode())));
        assertThat(members.countByUserId(id(busy))).isEqualTo(TeamService.MAX_TEAMS);
        call(busy, post("/api/teams"), Map.of("name", "하나 더"), 403);
        call(busy, post("/api/teams/join"), Map.of("inviteCode", friends.getInviteCode()), 403);
    }

    @Test
    void aRetriedCreateDoesNotMakeASecondTeam() throws Exception {
        var body = Map.of("name", "새 팀", "requestId", "team-" + UUID.randomUUID());
        var first = call(me, post("/api/teams"), body, 201);
        var again = call(me, post("/api/teams"), body, 200);
        assertThat(again.<Integer>read("$.team.id")).isEqualTo(first.<Integer>read("$.team.id"));
        assertThat(again.<List<?>>read("$.teams")).hasSize(3);
    }

    // --- 일정마다 팀 고르기 ---

    @Test
    void anEventIsSeenOnlyByTheTeamsChosenForIt() throws Exception {
        add(me, "친구만", friends.getId());
        add(me, "회사만", company.getId());
        add(me, "둘 다", friends.getId(), company.getId());
        var none = add(me, "아무도");
        assertThat(none.<Boolean>read("$.privateToMe")).isTrue();
        call(me, post("/api/schedules"), event("나만", "2031-05-10", true, friends.getId()), 201);

        assertThat(shown(friend, friends)).containsExactlyInAnyOrder("친구만", "둘 다");
        assertThat(shown(worker, company)).containsExactlyInAnyOrder("회사만", "둘 다");
        assertThat(shown(me, friends)).containsExactlyInAnyOrder("친구만", "둘 다");
        assertThat(shown(me, company)).containsExactlyInAnyOrder("회사만", "둘 다");
        assertThat(month(friend, friends).jsonString()).doesNotContain("teamIds");

        assertThat(searched(friend, friends, "만")).containsExactly("친구만");
        assertThat(searched(me, company, "만")).containsExactly("회사만");
        List<String> personal = call(me, get("/api/calendar/search").param("q", ""), null, 200).read("$.items[*].title");
        assertThat(personal).containsExactlyInAnyOrder("친구만", "회사만", "둘 다", "아무도", "나만");
    }

    @Test
    void changingTheChosenTeamsTakesEffectAndOldScreensCannotGuess() throws Exception {
        var saved = add(me, "옮김", friends.getId());
        long schedule = idOf(saved);
        var moved = event("옮김", "2031-05-10", false, company.getId());
        moved.put("revision", saved.read("$.revision", Long.class));
        var after = call(me, put("/api/schedules/" + schedule), moved, 200);
        assertThat(shown(friend, friends)).isEmpty();
        assertThat(shown(worker, company)).containsExactly("옮김");

        // 팀을 고르는 칸이 없는 예전 화면에서 고치면 고른 팀이 그대로 남는다
        var old = event("제목만", "2031-05-10", false);
        old.remove("teamIds");
        old.put("revision", after.read("$.revision", Long.class));
        after = call(me, put("/api/schedules/" + schedule), old, 200);
        assertThat(teamIdsOf(me, schedule)).containsExactly(company.getId());

        old.put("privateToMe", true);
        old.put("revision", after.read("$.revision", Long.class));
        after = call(me, put("/api/schedules/" + schedule), old, 200);
        assertThat(teamIdsOf(me, schedule)).isEmpty();

        // 여러 팀 중 어디에 보일지 알 수 없는 요청은 거절하고, 새 일정이면 나만 보기로 만든다
        old.put("privateToMe", false);
        old.put("revision", after.read("$.revision", Long.class));
        call(me, put("/api/schedules/" + schedule), old, 400);
        var fresh = event("예전 화면", "2031-05-10", false);
        fresh.remove("teamIds");
        assertThat(call(me, post("/api/schedules"), fresh, 201).<Boolean>read("$.privateToMe")).isTrue();
        assertThat(shown(worker, company)).isEmpty();
    }

    @Test
    void aTeamIAmNotInCannotBeChosen() throws Exception {
        Team other = teamService.create(id(person("남")), "남의 팀");
        call(me, post("/api/schedules"), event("침입", "2031-05-10", false, other.getId()), 400);
        call(me, post("/api/schedules"), event("침입", "2031-05-10", false, friends.getId(), other.getId()), 400);
        call(me, post("/api/schedules"), event("빈칸", "2031-05-10", false, (Long) null), 400);
        assertThat(db.queryForObject("select count(*) from schedule_teams where team_id = ?", Integer.class,
                other.getId())).isZero();
    }

    private DocumentContext addOnce(String title, boolean privateToMe, int expected, Long... teams) throws Exception {
        var body = event(title, "2031-05-10", privateToMe, teams);
        body.put("preventDuplicate", true);
        return call(me, post("/api/schedules"), body, expected);
    }

    @Test
    void theSameEventCanBeAddedForASeparateTeamOnly() throws Exception {
        addOnce("회의", false, 201, friends.getId());
        addOnce("회의", false, 201, company.getId());
        assertThat(shown(friend, friends)).containsExactly("회의");
        assertThat(shown(worker, company)).containsExactly("회의");
        addOnce("회의", false, 409, company.getId());

        // 팀이 하나라도 겹치거나 어느 한쪽이 나만 보기면 지금처럼 막는다
        addOnce("회식", false, 201, friends.getId());
        var refused = addOnce("회식", false, 409, friends.getId(), company.getId());
        assertThat(refused.<String>read("$.code")).isEqualTo("DUPLICATE_SCHEDULE");
        assertThat(refused.<String>read("$.message"))
                .isEqualTo("같은 날짜와 시간에 같은 제목의 일정이 이미 있어요. 색상은 기존 일정의 편집에서 바꿔 주세요.");
        addOnce("회식", true, 409);
        addOnce("회식", false, 409);
        addOnce("상담", true, 201);
        addOnce("상담", false, 409, company.getId());

        // 팀을 고르는 칸이 없는 예전 화면은 나만 보기로 만들므로 마찬가지다
        var old = event("회식", "2031-05-10", false);
        old.remove("teamIds");
        old.put("preventDuplicate", true);
        call(me, post("/api/schedules"), old, 409);
        assertThat(shown(worker, company)).containsExactly("회의");
    }

    @Test
    void onlyTheFirstTeamReceivesWhatWasAlreadyShared() throws Exception {
        MockHttpSession fresh = person("새내기");
        long open = idOf(add(fresh, "가입 전 공개"));
        call(fresh, post("/api/schedules"), event("가입 전 비공개", "2031-05-10", true), 201);
        call(fresh, post("/api/tasks/lists"), Map.of("id", "l1", "title", "공유 목록", "color", "primary"), 201);
        call(fresh, put("/api/tasks/lists/l1/share"), Map.of("shared", true), 200);
        call(fresh, post("/api/goals"), Map.of("title", "공유 목표", "requestId", "g-1"), 201);
        call(fresh, put("/api/goals/share"), Map.of("shared", true), 200);

        teamService.join(id(fresh), friends.getInviteCode());
        assertThat(teamIdsOf(fresh, open)).containsExactly(friends.getId());
        var first = month(friend, friends).jsonString();
        assertThat(first).contains("가입 전 공개", "공유 목록", "공유 목표").doesNotContain("가입 전 비공개");

        teamService.join(id(fresh), company.getInviteCode());
        assertThat(month(worker, company).jsonString()).contains("새내기")
                .doesNotContain("가입 전 공개", "공유 목록", "공유 목표");
        assertThat(month(friend, friends).jsonString()).contains("가입 전 공개", "공유 목록", "공유 목표");
    }

    // --- 나가기와 내보내기 ---

    @Test
    void leavingOneTeamNeitherLeaksNorDamagesTheOther() throws Exception {
        long onlyFriends = idOf(add(me, "친구만", friends.getId()));
        long both = idOf(add(me, "둘 다", friends.getId(), company.getId()));
        long onlyCompany = idOf(add(me, "회사만", company.getId()));
        call(me, put("/api/teams/" + company.getId() + "/memo"), Map.of("text", "회사 메모", "revision", 0), 200);

        leave(me, friends);

        assertThat(hidden(me, onlyFriends)).isTrue();
        assertThat(hidden(me, both)).isFalse();
        assertThat(teamIdsOf(me, both)).containsExactly(company.getId());
        assertThat(teamIdsOf(me, onlyCompany)).containsExactly(company.getId());
        assertThat(shown(friend, friends)).isEmpty();
        assertThat(shown(worker, company)).containsExactlyInAnyOrder("둘 다", "회사만");
        var left = call(me, get("/api/teams/me").param("teamId", friends.getId().toString()), null, 200);
        assertThat(left.<String>read("$.team.name")).isEqualTo("회사 팀");
        assertThat(left.<List<?>>read("$.teams")).hasSize(1);
        assertThat(call(me, get("/api/teams/" + company.getId() + "/memo"), null, 200).<String>read("$.text"))
                .isEqualTo("회사 메모");
        leaveAgainIsRefused();
    }

    private void leaveAgainIsRefused() throws Exception {
        call(me, post("/api/teams/leave"), Map.of("teamId", friends.getId()), 409);
        assertThat(members.countByUserId(id(me))).isEqualTo(1);
    }

    private long addWithSharedMemo(String title, Long... teams) throws Exception {
        var body = event(title, "2031-05-10", false, teams);
        body.putAll(Map.of("memo", title + " 메모", "memoShared", true));
        return idOf(call(me, post("/api/schedules"), body, 201));
    }

    @Test
    void aMemoSharedWithTheLeftTeamIsNotSharedAgainByPickingAnotherTeam() throws Exception {
        long onlyFriends = addWithSharedMemo("친구만", friends.getId());
        addWithSharedMemo("둘 다", friends.getId(), company.getId());
        leave(me, friends);
        // 다른 팀에 계속 보이는 일정은 메모 공유도 그대로다
        assertThat(month(worker, company).jsonString()).contains("둘 다 메모");

        var opened = event("친구만", "2031-05-10", false, company.getId());
        opened.put("revision", 1);
        var after = call(me, put("/api/schedules/" + onlyFriends), opened, 200);
        assertThat(after.<String>read("$.memo")).isEqualTo("친구만 메모");
        assertThat(after.<Boolean>read("$.memoShared")).isFalse();
        assertThat(shown(worker, company)).containsExactlyInAnyOrder("친구만", "둘 다");
        assertThat(month(worker, company).jsonString()).contains("둘 다 메모").doesNotContain("친구만 메모");
    }

    @Test
    void beingRemovedFromOneTeamWorksTheSameWay() throws Exception {
        long onlyCompany = idOf(add(me, "회사만", company.getId()));
        add(me, "친구만", friends.getId());
        call(worker, post("/api/teams/members/remove"), Map.of("teamId", friends.getId(), "userId", id(me)), 409);
        call(worker, post("/api/teams/members/remove"), Map.of("teamId", company.getId(), "userId", id(me)), 200);
        assertThat(hidden(me, onlyCompany)).isTrue();
        assertThat(shown(friend, friends)).containsExactly("친구만");
        assertThat(shown(worker, company)).isEmpty();
        // 다시 들어와도 예전 일정이 저절로 드러나지 않는다
        teamService.join(id(me), company.getInviteCode());
        assertThat(shown(worker, company)).isEmpty();
    }

    @Test
    void anEditFormOpenedBeforeLeavingCannotOverwrite() throws Exception {
        var saved = add(me, "열어 둠", friends.getId(), company.getId());
        leave(me, friends);
        var stale = event("고침", "2031-05-10", false, friends.getId(), company.getId());
        stale.put("revision", saved.read("$.revision", Long.class));
        call(me, put("/api/schedules/" + idOf(saved)), stale, 409);
        assertThat(shown(friend, friends)).isEmpty();
    }

    @Test
    void savingWhileLeavingNeverKeepsTheLeftTeam() throws Exception {
        for (int round = 0; round < 10; round++) {
            MockHttpSession racer = person("경합");
            teamService.join(id(racer), company.getInviteCode());
            teamService.create(id(racer), "남는 팀");
            Together.run(List.of(() -> {
                teamService.leave(id(racer), company.getId());
                return null;
            }, () -> mvc.perform(post("/api/schedules").session(racer).header(HEADER, "fetch")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsBytes(event("동시에", "2031-05-10", false, company.getId()))))));
            assertThat(db.queryForObject("select count(*) from schedule_teams t join schedules s on s.id = t.schedule_id"
                    + " where s.user_id = ? and t.team_id = ?", Integer.class, id(racer), company.getId())).isZero();
        }
    }

    @Test
    void leavingTheLastTeamKeepsTheChoiceForTheNextFirstTeam() throws Exception {
        add(me, "친구만", friends.getId());
        add(me, "회사만", company.getId());
        leave(me, friends);
        leave(me, company);
        Team next = teamService.create(id(me), "다음 팀");
        assertThat(shown(me, next)).containsExactly("회사만");
    }

    @Test
    void trashedEventsFollowTheSameRules() throws Exception {
        var kept = add(me, "복원", friends.getId(), company.getId());
        var lost = add(me, "숨김 복원", friends.getId());
        for (var row : List.of(kept, lost)) {
            call(me, delete("/api/schedules/" + idOf(row)).param("revision", row.read("$.revision", Long.class).toString()),
                    null, 204);
        }
        assertThat(shown(worker, company)).isEmpty();
        leave(me, friends);
        for (var row : List.of(kept, lost)) {
            Long revision = db.queryForObject("select revision from schedules where id = ?", Long.class, idOf(row));
            mvc.perform(post("/api/calendar/trash/" + idOf(row) + "/restore").session(me).header(HEADER, "fetch")
                    .param("revision", revision.toString()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"revision\":" + revision + "}")).andExpect(status().is2xxSuccessful());
        }
        assertThat(shown(worker, company)).containsExactly("복원");
        assertThat(hidden(me, idOf(lost))).isTrue();
    }

    // --- 반복 일정 ---

    @Test
    void everyOccurrenceKeepsItsTeamsAndOneCanDiffer() throws Exception {
        var schedule = event("주간 회의", "2031-05-05", false, company.getId());
        schedule.put("requestId", UUID.randomUUID().toString());
        call(me, post("/api/schedules/series"), Map.of("schedule", schedule,
                "repeat", Map.of("frequency", "DAILY", "until", "2031-05-08", "weekdays", List.of())), 201);
        assertThat(shown(worker, company)).hasSize(4);
        assertThat(shown(friend, friends)).isEmpty();

        List<Number> ids = month(me, company).read("$.members[*].schedules[*].id");
        long second = ids.get(1).longValue();
        edit(second, "THIS", "주간 회의", friends.getId());
        assertThat(shown(worker, company)).hasSize(3);
        assertThat(shown(friend, friends)).hasSize(1);

        // 제목만 전체로 고치면 회차마다 고른 팀은 그대로다
        edit(ids.get(0).longValue(), "ALL", "새 이름", company.getId());
        assertThat(shown(worker, company)).containsExactly("새 이름", "새 이름", "새 이름");
        assertThat(shown(friend, friends)).containsExactly("새 이름");

        // 팀을 바꿔 이후 회차에 적용한다
        edit(ids.get(2).longValue(), "FOLLOWING", "새 이름", friends.getId(), company.getId());
        assertThat(shown(friend, friends)).hasSize(3);
        assertThat(shown(worker, company)).hasSize(3);
    }

    private void edit(long schedule, String scope, String title, Long... teams) throws Exception {
        var view = call(me, get("/api/calendar/repeat/" + schedule), null, 200);
        var body = event(title, view.read("$.schedule.date"), false, teams);
        body.put("revision", view.read("$.schedule.revision", Long.class));
        call(me, put("/api/calendar/repeat/" + schedule + "/edit"), Map.of("requestId", UUID.randomUUID().toString(),
                "version", view.read("$.version"), "scope", scope, "schedule", body), 200);
    }

    // --- 약속과 빈 시간 ---

    private Map<String, Object> pick(Team team, MockHttpSession... people) {
        return Map.of("teamId", team.getId(), "date", "2031-05-10",
                "memberIds", LongStream.of(Arrays.stream(people).mapToLong(ManyTeamsTests::id).toArray()).boxed().toList());
    }

    @Test
    void freeTimeDoesNotRevealAnotherTeamsEvents() throws Exception {
        long shared = idOf(add(me, "친구 약속", friends.getId()));
        var free = call(worker, post("/api/calendar/collab/slots"), pick(company, me), 200).<List<?>>read("$");
        assertThat(free).hasSize(18);
        assertThat(call(friend, post("/api/calendar/collab/slots"), pick(friends, me), 200).<List<?>>read("$")).hasSize(16);
        // 내가 직접 볼 때는 내 일정을 모두 계산한다
        assertThat(call(me, post("/api/calendar/collab/slots"), pick(company, worker), 200).<List<?>>read("$")).hasSize(16);
        call(me, post("/api/calendar/collab/slots"), pick(company, friend), 404);
        call(me, post("/api/calendar/collab/schedules/" + shared + "/check"), pick(friends, friend), 200);
    }

    @Test
    void invitationsBelongToTheTeamTheyWereSentFrom() throws Exception {
        long meal = idOf(add(friend, "식사", friends.getId()));
        long meeting = idOf(add(worker, "회의", company.getId()));
        String root = "/api/calendar/collab";
        call(friend, post(root + "/schedules/" + meal + "/invites"), pick(friends, me), 200);
        call(worker, post(root + "/schedules/" + meeting + "/invites"), pick(company, me), 200);
        var inbox = call(me, get(root + "/inbox"), null, 200);
        assertThat(inbox.<List<String>>read("$[*].host")).containsExactlyInAnyOrder("친구", "동료");
        for (Number invitation : inbox.<List<Number>>read("$[*].id")) {
            call(me, put(root + "/inbox/" + invitation), Map.of("reply", "ACCEPTED"), 200);
        }
        assertThat(call(me, get(root + "/meetings").param("month", "2031-05"), null, 200).<List<?>>read("$")).hasSize(2);

        leave(me, friends);
        assertThat(call(me, get(root + "/inbox"), null, 200).<List<String>>read("$[*].host")).containsExactly("동료");
        assertThat(db.queryForList("select schedule_id from notifications where user_id = ? and schedule_id is not null",
                Long.class, id(me))).containsExactly(meeting);
        call(worker, delete(root + "/schedules/" + meeting + "/invites/" + id(me)), null, 200);
        assertThat(call(me, get(root + "/inbox"), null, 200).<List<?>>read("$")).isEmpty();
    }

    @Test
    void aPersonInBothTeamsIsInvitedOnlyOnce() throws Exception {
        teamService.join(id(friend), company.getInviteCode());
        long party = idOf(add(me, "모임", friends.getId(), company.getId()));
        String path = "/api/calendar/collab/schedules/" + party;
        call(me, post(path + "/invites"), pick(friends, friend), 200);
        call(me, post(path + "/invites"), pick(company, friend), 200);
        assertThat(call(me, get(path), null, 200).<List<?>>read("$.guests")).hasSize(1);
        assertThat(call(friend, get("/api/calendar/collab/inbox"), null, 200).<List<?>>read("$")).hasSize(1);
    }

    // --- 할 일 목록과 목표 ---

    @Test
    void listsAndGoalsAreSharedPerTeam() throws Exception {
        call(me, post("/api/tasks/lists"), Map.of("id", "work", "title", "업무 목록", "color", "primary"), 201);
        call(me, post("/api/goals"), Map.of("title", "승진", "requestId", "goal-1"), 201);
        call(me, put("/api/tasks/lists/work/share"), Map.of("shared", true), 400);
        call(me, put("/api/goals/share"), Map.of("shared", true), 400);
        var only = Map.of("shared", true, "teamIds", List.of(company.getId()));
        assertThat(call(me, put("/api/tasks/lists/work/share"), only, 200).<List<Integer>>read("$.teamIds"))
                .containsExactly(company.getId().intValue());
        assertThat(call(me, put("/api/goals/share"), only, 200).<List<Integer>>read("$.teamIds"))
                .containsExactly(company.getId().intValue());
        assertThat(month(worker, company).jsonString()).contains("업무 목록", "승진");
        assertThat(month(friend, friends).jsonString()).doesNotContain("업무 목록", "승진");

        leave(me, company);
        assertThat(month(friend, friends).jsonString()).doesNotContain("업무 목록", "승진");
        var goals = call(me, get("/api/goals"), null, 200);
        assertThat(goals.<Boolean>read("$.shared")).isFalse();
        assertThat(goals.<List<?>>read("$.teamIds")).isEmpty();
        assertThat(call(me, get("/api/tasks"), null, 200).<List<Boolean>>read("$.lists[*].shared")).containsOnly(false);
    }

    // --- 탈퇴 ---

    @Test
    void restoringAnAccountKeepsPersonalDataWithoutReopeningSharesOrInvitations() throws Exception {
        long uid = id(me);
        long meeting = addWithSharedMemo("복구 일정", friends.getId(), company.getId());
        call(me, post("/api/calendar/collab/schedules/" + meeting + "/invites"), pick(friends, friend), 200);
        call(me, post("/api/tasks/lists"), Map.of("id", "restore", "title", "복구 목록", "color", "primary"), 201);
        call(me, post("/api/goals"), Map.of("title", "복구 목표", "requestId", "restore-goal"), 201);
        var both = Map.of("shared", true, "teamIds", List.of(friends.getId(), company.getId()));
        call(me, put("/api/tasks/lists/restore/share"), both, 200);
        call(me, put("/api/goals/share"), both, 200);
        assertThat(month(friend, friends).jsonString()).contains("복구 일정 메모", "복구 목록", "복구 목표");
        String notices = "select count(*) from notifications where user_id = ? and schedule_id = ?";
        assertThat(db.queryForObject(notices, Integer.class, id(friend), meeting)).isOne();

        deletions.requestDeletion(uid);
        assertThat(db.queryForObject(notices, Integer.class, id(friend), meeting)).isZero();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> teamService.join(uid, friends.getInviteCode()))
                .isInstanceOf(TeamRuleException.class);
        int version = db.queryForObject("select session_version from users where id = ?", Integer.class, uid);
        deletions.restore(uid, version);
        assertThat(members.countByUserId(uid)).isZero();
        assertThat(db.queryForObject("select memo from schedules where id = ? and private_to_me = true and memo_shared = false",
                String.class, meeting)).isEqualTo("복구 일정 메모");
        assertThat(db.queryForObject("select title from task_lists where user_id = ? and shared = false",
                String.class, uid)).isEqualTo("복구 목록");
        assertThat(db.queryForObject("select title from goals where user_id = ?", String.class, uid)).isEqualTo("복구 목표");
        teamService.join(uid, company.getInviteCode());
        assertThat(month(worker, company).jsonString()).doesNotContain("복구 일정", "복구 목록", "복구 목표");
        assertThat(month(friend, friends).jsonString()).doesNotContain("복구 일정", "복구 목록", "복구 목표");
    }

    @Test
    void deletingTheAccountLeavesEveryTeamAndTheOthersStay() throws Exception {
        add(me, "둘 다", friends.getId(), company.getId());
        Team alone = teamService.create(id(me), "혼자 팀");
        deletions.requestDeletion(id(me));
        assertThat(members.countByUserId(id(me))).isZero();
        assertThat(shown(friend, friends)).isEmpty();
        assertThat(shown(worker, company)).isEmpty();
        assertThat(db.queryForObject("select count(*) from teams where id = ?", Integer.class, alone.getId())).isZero();
        assertThat(members.countByTeamId(friends.getId())).isEqualTo(1);
        assertThat(members.countByTeamId(company.getId())).isEqualTo(1);
        assertThat(db.queryForObject("select count(*) from schedule_teams t join schedules s on s.id = t.schedule_id"
                + " where s.user_id = ?", Integer.class, id(me))).isZero();
    }

    @Test
    void theSettingsScreenNamesEveryTeam() throws Exception {
        assertThat(teamService.teamNameOf(id(me))).isEqualTo("친구 팀, 회사 팀");
    }
}
