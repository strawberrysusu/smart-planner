package com.planner.calendar;

import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.planner.calendar.CalendarResponses.DayLabelRequest;
import com.planner.label.Label;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class CustomDayLabelTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CalendarService calendarService;

    private MockHttpSession account(String id) throws Exception {
        return TestAccounts.surveyed(mvc, "custom-day-" + id + "@example.com", id, "STUDENT", "TEAM");
    }

    private ResultActions month(MockHttpSession session) throws Exception {
        return mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(status().isOk());
    }

    private long firstLabel(MockHttpSession session) throws Exception {
        String body = month(session).andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(body, "$.labels[0].id").longValue();
    }

    private ResultActions set(MockHttpSession session, int day, String json) throws Exception {
        return mvc.perform(put("/api/day-labels/2026-12-" + day).session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private String create(MockHttpSession session, int day, long id, String name, String color) throws Exception {
        String body = set(session, day, """
                {"labelId":%d,"previousLabelId":0,"customName":"%s","customColor":"%s"}
                """.formatted(id, name, color))
                .andExpect(status().isOk()).andExpect(jsonPath("$.labelId").value(-1))
                .andExpect(jsonPath("$.customName").value(name.strip())).andExpect(jsonPath("$.customColor").value(color))
                .andReturn().getResponse().getContentAsString();
        String revision = JsonPath.read(body, "$.customRevision");
        assertThat(UUID.fromString(revision).toString()).isEqualTo(revision);
        return revision;
    }

    @Test
    void validatesVirtualLabelAndAllSevenColorsWithoutAddingToSettings() throws Exception {
        MockHttpSession me = account("colors");
        for (String fields : List.of("", ",\"customName\":\"가\"", ",\"customColor\":\"blue\"",
                ",\"customName\":\" \",\"customColor\":\"blue\"",
                ",\"customName\":\"ㅤ\u200b\",\"customColor\":\"blue\"",
                ",\"customName\":\"12345678901\",\"customColor\":\"blue\"",
                ",\"customName\":\"가\",\"customColor\":\"red\"")) {
            set(me, 10, "{\"labelId\":-1,\"previousLabelId\":0" + fields + "}").andExpect(status().isBadRequest());
        }
        String forged = """
                {"labelId":%d,"previousLabelId":0,"customName":"비밀","customColor":"blue"}
                """;
        set(me, 10, forged.formatted(firstLabel(me))).andExpect(status().isBadRequest());
        set(me, 10, forged.formatted(-2)).andExpect(status().isBadRequest());
        int day = 10;
        for (String color : Label.COLORS) {
            create(me, day++, -1, "  123456789가  ", color);
        }
        month(me).andExpect(jsonPath("$.dayLabels.length()").value(7)).andExpect(jsonPath("$.labels.length()").value(5));
    }

    @Test
    void realOtherMustBelongToMeAndItsRenameAndDeletionCannotEraseCustomDays() throws Exception {
        MockHttpSession me = account("actual");
        String labels = mvc.perform(post("/api/labels").session(me).headers(settingsHeaders(mvc, me)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"기타\",\"color\":\"green\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = JsonPath.<Number>read(labels, "$.labels[5].id").longValue();
        String custom = """
                {"labelId":%d,"previousLabelId":0,"customName":"진료","customColor":"purple"}
                """.formatted(id);
        set(account("foreign"), 12, custom).andExpect(status().isBadRequest());
        String revision = create(me, 12, id, "진료", "purple");
        create(me, 13, -1, "휴가", "yellow");
        // 예전 화면이 실제 기타만 선택한 날은 일반 라벨로 남아요.
        set(me, 14, "{\"labelId\":" + id + ",\"previousLabelId\":0}").andExpect(status().isOk())
                .andExpect(jsonPath("$.labelId").value(id)).andExpect(jsonPath("$.customName").doesNotHaveJsonPath());
        mvc.perform(put("/api/labels/" + id).session(me).headers(settingsHeaders(mvc, me)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"여행","color":"green","previousName":"기타","previousColor":"green"}
                        """))
                .andExpect(status().isOk());
        set(me, 15, custom).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/labels/" + id).session(me).headers(settingsHeaders(mvc, me)).header(HEADER, "fetch").param("dayCount", "1"))
                .andExpect(status().isOk());
        month(me).andExpect(jsonPath("$.dayLabels.length()").value(2))
                .andExpect(jsonPath("$.dayLabels[?(@.date=='2026-12-12')].customRevision").value(org.hamcrest.Matchers.contains(revision)))
                .andExpect(jsonPath("$.dayLabels[?(@.date=='2026-12-13')].customName").value(org.hamcrest.Matchers.contains("휴가")));
    }

    @Test
    void staleUpdateReplacementAndDeleteAreRejectedEvenAfterRecreation() throws Exception {
        MockHttpSession me = account("stale");
        long normal = firstLabel(me);
        String first = create(me, 16, -1, "첫날", "teal");
        String edit = """
                {"labelId":-1,"previousLabelId":-1,"customName":"수정","customColor":"green"%s}
                """;
        String replace = "{\"labelId\":" + normal + ",\"previousLabelId\":-1%s}";
        String withRevision = ",\"previousCustomRevision\":\"%s\"";
        String changed = set(me, 16, edit.formatted(withRevision.formatted(first))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String second = JsonPath.read(changed, "$.customRevision");
        assertThat(second).isNotBlank().isNotEqualTo(first);
        for (String extra : List.of("", withRevision.formatted(first))) {
            for (String body : List.of(edit, replace)) {
                set(me, 16, body.formatted(extra)).andExpect(status().isConflict())
                        .andExpect(jsonPath("$.code").value(CalendarRuleException.DAY_LABEL_CHANGED));
            }
        }
        String url = "/api/day-labels/2026-12-16?labelId=-1";
        for (String suffix : List.of("", "&previousCustomRevision=" + first)) {
            mvc.perform(delete(url + suffix).session(me).header(HEADER, "fetch")).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(CalendarRuleException.DAY_LABEL_CHANGED));
        }
        month(me).andExpect(jsonPath("$.dayLabels[0].customRevision").value(second))
                .andExpect(jsonPath("$.dayLabels[0].customName").value("수정"))
                .andExpect(jsonPath("$.dayLabels[0].customColor").value("green"));
        mvc.perform(delete(url).session(me).header(HEADER, "fetch").param("previousCustomRevision", second))
                .andExpect(status().isNoContent());
        String third = create(me, 16, -1, "수정", "green");
        assertThat(third).isNotEqualTo(second);
        mvc.perform(delete(url).session(me).header(HEADER, "fetch").param("previousCustomRevision", second))
                .andExpect(status().isConflict());
        set(me, 16, replace.formatted(withRevision.formatted(third))).andExpect(status().isOk());
        month(me).andExpect(jsonPath("$.dayLabels[0].labelId").value(normal))
                .andExpect(jsonPath("$.dayLabels[0].customName").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.dayLabels[0].customColor").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.dayLabels[0].customRevision").doesNotHaveJsonPath());
    }

    @Test
    void simultaneousCustomEditsHaveOnlyOneWinner() throws Exception {
        MockHttpSession me = account("race");
        String current = create(me, 17, -1, "이전", "teal");
        String user = mvc.perform(get("/api/auth/me").session(me)).andReturn().getResponse().getContentAsString();
        long id = JsonPath.<Number>read(user, "$.id").longValue();
        LocalDate date = LocalDate.of(2026, 12, 17);
        List<Object> results = Together.run(List.of(
                () -> calendarService.setDayLabel(id, date, new DayLabelRequest(-1L, -1L, "수정1", "blue", current)),
                () -> calendarService.setDayLabel(id, date, new DayLabelRequest(-1L, -1L, "수정2", "gray", current))));
        assertThat(results).filteredOn(DayLabel.class::isInstance).hasSize(1);
        assertThat(results).filteredOn(r -> r instanceof CalendarRuleException e && e.getStatus().value() == 409).hasSize(1);
    }

    @Test
    void teamOnlySeesOneGenericGrayLabelEvenForSelfAndPreviousMonthOrigins() throws Exception {
        MockHttpSession leader = account("leader");
        MockHttpSession member = account("member");
        String team = mvc.perform(post("/api/teams").session(leader).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"라벨팀\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String invite = JsonPath.read(team, "$.team.inviteCode");
        mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + invite + "\"}"))
                .andExpect(status().isOk());
        String revision = create(member, 30, -1, "개인진료", "purple");
        create(member, 31, -1, "개인면접", "green");
        mvc.perform(post("/api/schedules").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        {"date":"2026-12-30","endDate":"2027-01-02","startTime":"09:00","endTime":"10:00","title":"공개 일정"}
                        """))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/calendar").param("month", "2027-01").session(member))
                .andExpect(jsonPath("$.dayLabels[0].customRevision").value(revision));
        for (MockHttpSession viewer : List.of(leader, member)) {
            for (String month : List.of("2026-12", "2027-01")) {
                String body = mvc.perform(get("/api/teams/calendar").param("month", month).session(viewer))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.members[0].labels.length()").value(0))
                        .andExpect(jsonPath("$.members[1].labels.length()").value(1))
                        .andExpect(jsonPath("$.members[1].labels[0].id").value(-1))
                        .andExpect(jsonPath("$.members[1].labels[0].name").value("기타"))
                        .andExpect(jsonPath("$.members[1].labels[0].color").value("gray"))
                        .andExpect(jsonPath("$.members[1].dayLabels.length()").value(month.equals("2026-12") ? 2 : 1))
                        .andExpect(jsonPath("$.members[1].dayLabels[0].labelId").value(-1))
                        .andReturn().getResponse().getContentAsString();
                assertThat(body).doesNotContain("customName", "customColor", "customRevision", revision,
                        "개인진료", "개인면접", "purple", "green");
            }
        }
    }
}
