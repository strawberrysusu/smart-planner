package com.planner.calendar.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.planner.auth.LoginSession;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.support.TestAccounts;
import com.planner.team.Team;
import com.planner.team.TeamMember;
import com.planner.team.TeamMemberRepository;
import com.planner.team.TeamRepository;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
@Transactional
class CalendarSearchTests {
    private static final String API = "/api/calendar/search";
    @Autowired MockMvc mvc;
    @Autowired ScheduleRepository schedules;
    @Autowired TeamRepository teams;
    @Autowired TeamMemberRepository members;

    MockHttpSession login(String name) throws Exception {
        return TestAccounts.surveyed(mvc, "global-search-" + name + "@example.com", name, "STUDENT", "TEAM");
    }
    Long id(MockHttpSession session) { return (Long) session.getAttribute(LoginSession.USER_ID); }
    Schedule add(MockHttpSession who, String date, String endDate, String endTime, String title, boolean hidden) {
        return schedules.saveAndFlush(new Schedule(id(who), LocalDate.parse(date), endDate == null ? null : LocalDate.parse(endDate),
                LocalTime.of(22, 0), endTime == null ? null : LocalTime.parse(endTime), title, null, hidden, null));
    }

    String read(MockHttpSession who, String... pairs) throws Exception {
        var request = get(API).session(who);
        for (int i = 0; i < pairs.length; i += 2) request.param(pairs[i], pairs[i + 1]);
        return mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
    List<String> titles(String body) { return JsonPath.read(body, "$.items[*].title"); }

    @Test void distinguishesAllDayFromMidnightStart() throws Exception {
        var me = login("midnight");
        var day = LocalDate.of(2031, 7, 10);
        schedules.saveAndFlush(new Schedule(id(me), day, day, LocalTime.MIDNIGHT, LocalTime.of(23, 59), "연차", null, false, null));
        schedules.saveAndFlush(new Schedule(id(me), day, day, LocalTime.MIDNIGHT, LocalTime.of(7, 0), "야간", null, false, null));
        Map<String, Object> allDay = JsonPath.read(read(me, "q", "연차"), "$.items[0]");
        Map<String, Object> timed = JsonPath.read(read(me, "q", "야간"), "$.items[0]");
        assertThat(allDay).containsEntry("allDay", true);
        assertThat(timed).containsEntry("startTime", "00:00").doesNotContainKey("allDay");
    }

    @Test void personalAndTeamUseOnlyAuthorizedTitlesAndNeverReturnTrashedRows() throws Exception {
        var me = login("mine"); var peer = login("peer"); var outsider = login("outside");
        var team = teams.saveAndFlush(new Team("검색 팀", "FIND123"));
        members.saveAndFlush(new TeamMember(team.getId(), id(me)));
        var membership = members.saveAndFlush(new TeamMember(team.getId(), id(peer)));
        add(me, "1999-03-01", null, null, "내 비밀", true);
        add(peer, "2039-03-01", null, null, "동료의 숨은 제목", true);
        add(peer, "2039-03-02", null, null, "Team%_", false);
        add(outsider, "2039-03-01", null, null, "외부 일정", false);
        var trash = add(me, "2039-03-03", null, null, "삭제 일정", false);
        trash.moveToTrash(LocalDateTime.now()); schedules.flush();
        assertThat(titles(read(me))).containsExactly("내 비밀");
        assertThat(titles(read(me, "scope", "team"))).containsExactly("내 비밀", "비공개 일정", "Team%_");
        assertThat(titles(read(me, "scope", "team", "q", "숨은"))).isEmpty();
        var masked = read(me, "scope", "team", "q", "2039-03-01");
        assertThat(titles(masked)).containsExactly("비공개 일정");
        Map<String,Object> row = JsonPath.read(masked, "$.items[0]");
        assertThat(row).containsEntry("id", null).containsOnlyKeys("id", "title", "date", "ownerId", "matchDate", "startTime");
        assertThat(titles(read(peer, "scope", "team", "q", "숨은"))).containsExactly("동료의 숨은 제목");
        assertThat(titles(read(me, "scope", "team", "q", "tEAM%_"))).containsExactly("Team%_");
        assertThat(titles(read(me, "scope", "team", "q", "%"))).containsExactly("Team%_");
        assertThat(titles(read(me, "q", "2039-03-03"))).isEmpty();
        assertThat(titles(read(outsider, "scope", "team", "teamId", team.getId().toString()))).isEmpty();
        members.delete(membership); members.flush();
        assertThat(titles(read(me, "scope", "team"))).containsExactly("내 비밀");
    }

    @Test void searchesOnlyVisibleMemosAndAddressesAcrossYears() throws Exception {
        var me = login("reader"); var peer = login("author");
        var team = teams.saveAndFlush(new Team("공유 팀", "MEMO123"));
        members.saveAndFlush(new TeamMember(team.getId(), id(me)));
        members.saveAndFlush(new TeamMember(team.getId(), id(peer)));
        add(me, "1999-05-01", null, null, "옛 일정", true)
                .applyDetails(new Schedule.Details("Cafe%_", false, "서울역", null, null));
        add(peer, "2040-05-01", null, null, "공개", false)
                .applyDetails(new Schedule.Details("혼자만", false, "Busan역", null, null));
        add(peer, "2041-05-01", null, null, "공유", false)
                .applyDetails(new Schedule.Details("Cafe%_", true, null, null, null));
        add(peer, "2042-05-01", null, null, "숨김", true)
                .applyDetails(new Schedule.Details("Cafe%_", true, "Busan역", null, null));
        schedules.flush();
        assertThat(titles(read(me, "q", "cAFE%_"))).containsExactly("옛 일정");
        assertThat(titles(read(me, "q", "서울"))).containsExactly("옛 일정");
        assertThat(titles(read(me, "scope", "team", "q", "Cafe"))).containsExactly("옛 일정", "공유");
        assertThat(titles(read(me, "scope", "team", "q", "busan"))).containsExactly("공개");
        assertThat(titles(read(me, "scope", "team", "q", "혼자만"))).isEmpty();
        assertThat(titles(read(peer, "scope", "team", "q", "혼자만"))).containsExactly("공개");
    }

    @Test void inclusiveRangeAndDateTermIntersectAndNavigateToActuallyOccupiedDay() throws Exception {
        var me = login("dates");
        add(me, "2031-12-01", "2032-01-02", "00:00", "묵은 기간", false);
        add(me, "2031-12-31", null, "06:00", "야간", false);
        add(me, "2031-12-31", null, "00:00", "자정 종료", false);
        add(me, "2031-12-31", "2032-01-01", "00:00", "명시 자정 종료", false);
        add(me, "2032-01-02", null, null, "이후", false);
        var day = read(me, "q", "2032-01-01");
        assertThat(titles(day)).containsExactly("묵은 기간", "야간");
        assertThat(JsonPath.<List<String>>read(day, "$.items[*].matchDate")).containsOnly("2032-01-01");
        assertThat(titles(read(me, "q", "2032-01", "from", "2032-01-02"))).containsExactly("이후");
        assertThat(titles(read(me, "q", "2032-01-01", "to", "2031-12-31"))).isEmpty();
        assertThat(titles(read(me, "q", "야간", "from", "2032-01-01", "to", "2032-01-01"))).containsExactly("야간");
    }

    @Test void stablePagesAcrossYearsAndBoundedInput() throws Exception {
        var me = login("pages");
        add(me, "1999-01-01", null, null, "A", false);
        add(me, "2099-01-01", null, null, "B", false);
        add(me, "2099-01-01", null, null, "C", false);
        var p0 = read(me, "page", "0", "size", "2"); var p1 = read(me, "page", "1", "size", "2");
        assertThat(titles(p0)).containsExactly("A", "B");
        assertThat(titles(p1)).containsExactly("C");
        assertThat(JsonPath.<Boolean>read(p0,"$.hasNext")).isTrue();
        assertThat(JsonPath.<Boolean>read(p1,"$.hasNext")).isFalse();
        for (var input : List.of(get(API).param("size", "51"), get(API).param("size", "0"), get(API).param("page", "-1"),
                get(API).param("page", "10001"), get(API).param("scope", "other"), get(API).param("q", "x".repeat(101)),
                get(API).param("from", "2031-02-29"), get(API).param("from", "2031-03-01").param("to", "2031-02-28")))
            mvc.perform(input.session(me)).andExpect(status().isBadRequest());
        mvc.perform(get(API)).andExpect(status().isUnauthorized());
    }
}
