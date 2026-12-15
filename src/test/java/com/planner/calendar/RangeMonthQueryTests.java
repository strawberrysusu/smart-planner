package com.planner.calendar;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalTime;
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
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class RangeMonthQueryTests {

    @Autowired private MockMvc mvc;
    @Autowired private ScheduleRepository repository;

    private Schedule save(long owner, String date, String endDate, String start, String end, String title) {
        return repository.saveAndFlush(new Schedule(owner, LocalDate.parse(date),
                endDate == null ? null : LocalDate.parse(endDate), LocalTime.parse(start),
                end == null ? null : LocalTime.parse(end), title, null, false, null));
    }

    @Test
    @Transactional
    void repositoryUnionsOnlyActualOverlapsForRequestedOwners() {
        long a = 89001L, b = 89002L, outsider = 89003L;
        LocalDate first = LocalDate.of(2027, 1, 1), last = LocalDate.of(2027, 1, 31);
        var max = save(a, "2026-01-01", "2027-01-01", "00:00", "23:59", "최대 366일");
        var shared = save(b, "2026-11-10", "2027-01-02", "12:00", "00:00", "1월 1일까지");
        var legacy = save(a, "2026-12-31", null, "23:00", "06:00", "기존 야간");
        var local = save(b, "2027-01-31", "2027-02-05", "00:00", "23:59", "월말 시작");
        save(a, "2026-12-20", "2027-01-01", "14:00", "00:00", "1월에는 안 보임");
        save(a, "2026-12-31", null, "23:00", "00:00", "기존 자정");
        save(a, "2026-12-31", null, "15:00", null, "끝 시각 없음");
        save(a, "2026-01-01", "2026-12-31", "00:00", "23:59", "이미 끝남");
        save(a, "2027-02-01", "2027-02-03", "00:00", "23:59", "아직 시작하지 않음");
        save(outsider, "2026-12-25", "2027-01-05", "00:00", "23:59", "팀 밖");

        assertThat(repository.findForMonth(List.of(a, b), first, last)).extracting(Schedule::getId)
                .containsExactly(max.getId(), shared.getId(), legacy.getId(), local.getId());
        assertThat(repository.findForMonth(List.of(a), first, last)).extracting(Schedule::getId)
                .containsExactly(max.getId(), legacy.getId());
        assertThat(repository.findForMonth(List.of(), first, last)).isEmpty();
    }

    @Test
    void personalAndTeamApisPreserveOriginAndPrivacyAcrossYearBoundary() throws Exception {
        var owner = TestAccounts.surveyed(mvc, "month-range-owner@example.com", "주인", "STUDENT", "TEAM");
        var peer = TestAccounts.surveyed(mvc, "month-range-peer@example.com", "동료", "STUDENT", "TEAM");
        String created = postJson(owner, "/api/teams", "{\"name\":\"범위\"}", 201);
        String code = JsonPath.read(created, "$.team.inviteCode");
        postJson(peer, "/api/teams/join", "{\"inviteCode\":\"" + code + "\"}", 200);
        long visible = add(owner, "2026-11-23", "2027-01-01", "00:00", "23:59", "연말 여행", false);
        long hidden = add(owner, "2026-11-24", "2027-02-01", "09:00", "00:00", "개인 상담", true);
        add(owner, "2026-12-01", "2027-01-01", "10:00", "00:00", "12월에 끝", false);
        add(owner, "2026-12-31", null, "22:00", "06:00", "기존 야간", false);
        long peerId = add(peer, "2027-01-18", "2027-03-01", "09:00", "08:00", "동료 일정", false);

        String nov = readMonth(owner, "/api/calendar", "2026-11");
        int publicLabel = JsonPath.read(nov, "$.labels[0].id"), privateLabel = JsonPath.read(nov, "$.labels[1].id");
        labelDay(owner, "2026-11-23", publicLabel);
        labelDay(owner, "2026-12-31", publicLabel);
        labelDay(owner, "2026-11-24", privateLabel);
        labelDay(owner, "2026-11-25", privateLabel);

        String personal = readMonth(owner, "/api/calendar", "2027-01");
        List<Map<String, Object>> own = JsonPath.read(personal, "$.schedules");
        assertThat(own).extracting(s -> s.get("title")).containsExactly("연말 여행", "개인 상담", "기존 야간");
        assertThat(own.get(0)).containsEntry("date", "2026-11-23").containsEntry("endDate", "2027-01-01")
                .containsEntry("startTime", "00:00").containsEntry("endTime", "23:59");
        assertThat(id(own.get(0))).isEqualTo(visible);
        assertThat(id(own.get(1))).isEqualTo(hidden);
        assertThat(JsonPath.<List<String>>read(personal, "$.dayLabels[*].date"))
                .containsExactlyInAnyOrder("2026-11-23", "2026-11-24", "2026-12-31");
        assertThat(JsonPath.<List<?>>read(readMonth(owner, "/api/calendar", "2027-02"), "$.schedules")).isEmpty();
        assertThat(JsonPath.<List<String>>read(nov, "$.schedules[*].title")).containsExactly("연말 여행", "개인 상담");
        assertThat(JsonPath.<List<String>>read(readMonth(owner, "/api/calendar", "2026-12"), "$.schedules[*].title"))
                .containsExactly("연말 여행", "개인 상담", "12월에 끝", "기존 야간");

        String team = readMonth(peer, "/api/teams/calendar", "2027-01");
        List<Map<String, Object>> others = JsonPath.read(team, "$.members[0].schedules");
        assertThat(others).extracting(s -> s.get("title")).containsExactly("연말 여행", "비공개 일정", "기존 야간");
        assertThat(id(others.get(0))).isEqualTo(visible);
        assertThat(others.get(1).get("id")).isNull();
        assertThat(others.get(1)).containsEntry("date", "2026-11-24").containsEntry("endDate", "2027-02-01");
        assertThat(team).doesNotContain("개인 상담");
        assertThat(JsonPath.<List<String>>read(team, "$.members[0].dayLabels[*].date"))
                .containsExactlyInAnyOrder("2026-11-23", "2026-12-31");
        assertThat(JsonPath.<List<Integer>>read(team, "$.members[0].labels[*].id")).containsExactly(publicLabel);
        assertThat(id(JsonPath.read(team, "$.members[1].schedules[0]"))).isEqualTo(peerId);
        assertThat(JsonPath.<List<?>>read(readMonth(peer, "/api/teams/calendar", "2027-02"), "$.members[0].schedules"))
                .isEmpty();
        String asOwner = readMonth(owner, "/api/teams/calendar", "2027-01");
        assertThat(id(JsonPath.read(asOwner, "$.members[0].schedules[1]"))).isEqualTo(hidden);
    }

    private long add(MockHttpSession who, String date, String endDate, String start, String end,
            String title, boolean hidden) throws Exception {
        String range = endDate == null ? "" : ",\"endDate\":\"" + endDate + "\"";
        String json = """
                {"date":"%s", "startTime":"%s", "endTime":"%s", "title":"%s", "privateToMe":%s %s}
                """.formatted(date, start, end, title, hidden, range);
        Number id = JsonPath.read(postJson(who, "/api/schedules", json, 201), "$.id");
        return id.longValue();
    }

    private long id(Map<String, Object> schedule) {
        return ((Number) schedule.get("id")).longValue();
    }

    private void labelDay(MockHttpSession who, String date, int labelId) throws Exception {
        mvc.perform(put("/api/day-labels/" + date).session(who).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"labelId\":" + labelId + ",\"previousLabelId\":0}"))
                .andExpect(status().isOk());
    }

    private String readMonth(MockHttpSession who, String path, String month) throws Exception {
        return mvc.perform(get(path).session(who).param("month", month)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private String postJson(MockHttpSession who, String path, String body, int statusCode) throws Exception {
        return mvc.perform(post(path).session(who).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(statusCode)).andReturn().getResponse().getContentAsString();
    }
}
