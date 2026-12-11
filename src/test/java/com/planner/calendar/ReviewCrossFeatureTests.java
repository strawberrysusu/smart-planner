package com.planner.calendar;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.planner.notification.ReminderService;
import com.planner.support.TestAccounts;
import tools.jackson.databind.json.JsonMapper;

// Separate H2 context: advancing the real reminder scanner must not process other test classes' rows.
@SpringBootTest(properties = "spring.datasource.generate-unique-name=true")
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ReviewCrossFeatureTests {
    @Autowired MockMvc mvc;
    @Autowired JsonMapper mapper;
    @Autowired ReminderService reminders;

    private record Team(MockHttpSession owner, MockHttpSession guest, long guestId) {}

    private String call(MockHttpSession session, MockHttpServletRequestBuilder request, int expected) throws Exception {
        return mvc.perform(request.session(session).header(HEADER, "fetch"))
                .andExpect(status().is(expected)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder req, Map<String, ?> fields) {
        return req.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(fields));
    }

    private DocumentContext read(MockHttpSession session, MockHttpServletRequestBuilder request) throws Exception {
        return JsonPath.parse(call(session, request, 200));
    }

    private Team team(String key) throws Exception {
        var owner = TestAccounts.surveyed(mvc, "cross-" + key + "-a@example.com", "주최자", "STUDENT", "TEAM");
        var guest = TestAccounts.surveyed(mvc, "cross-" + key + "-b@example.com", "참석자", "STUDENT", "TEAM");
        var created = JsonPath.parse(call(owner, body(post("/api/teams"), Map.of("name", "교차검증")), 201));
        call(guest, body(post("/api/teams/join"), Map.of("inviteCode", created.read("$.team.inviteCode", String.class))), 200);
        return new Team(owner, guest, read(guest, get("/api/auth/me")).read("$.id", Long.class));
    }

    private DocumentContext search(MockHttpSession session, String scope, String term) throws Exception {
        return read(session, get("/api/calendar/search").param("scope", scope).param("q", term));
    }

    private static List<Long> ids(DocumentContext response, String path) {
        return response.<List<Number>>read(path).stream().map(Number::longValue).toList();
    }

    @Test
    void archivingOneOccurrenceHidesItsSearchHitReminderAndInvitationUntilRestored() throws Exception {
        var t = team("lifecycle");
        LocalDate day = LocalDate.now().plusYears(1).withDayOfMonth(10);
        String title = "Series review";
        var event = JsonPath.parse(call(t.owner, body(post("/api/schedules"), Map.of(
                "title", title, "date", day.toString(), "startTime", "14:00")), 201));
        long id = event.read("$.id", Long.class);
        String repeat = "/api/calendar/repeat/" + id;
        String extra = "/api/schedules/" + id + "/extra-reminders";
        String inbox = "/api/calendar/collab/inbox";
        var single = read(t.owner, get(repeat));
        call(t.owner, body(post(repeat), Map.of("frequency", "DAILY", "until", day.plusDays(1).toString(),
                "version", single.read("$.version", String.class), "requestId", UUID.randomUUID().toString())), 200);
        var hits = search(t.owner, "personal", title);
        assertThat(hits.<List<?>>read("$.items")).hasSize(2);
        long sibling = hits.read("$.items[1].id", Long.class);
        assertThat(sibling).isNotEqualTo(id);
        call(t.owner, put(extra + "/30"), 200);
        call(t.owner, body(post("/api/calendar/collab/schedules/{id}/invites", id), Map.of("memberIds", List.of(t.guestId))), 200);
        long invitation = read(t.guest, get(inbox)).read("$[0].id", Long.class);
        call(t.guest, body(put(inbox + "/" + invitation), Map.of("reply", "ACCEPTED")), 200);

        var state = read(t.owner, get(repeat));
        call(t.owner, delete("/api/schedules/{id}", id).param("revision", state.read("$.schedule.revision").toString()), 204);
        assertThat(ids(search(t.owner, "personal", title), "$.items[*].id")).containsExactly(sibling);
        call(t.owner, get(repeat), 404);
        assertThat(read(t.owner, get("/api/calendar/repeat/{id}", sibling)).read("$.count", Integer.class)).isOne();
        call(t.owner, get(extra), 404);
        assertThat(read(t.guest, get(inbox)).<List<?>>read("$")).isEmpty();
        assertThat(reminders.sendDueReminders(day.atTime(13, 30))).isZero();

        var trash = read(t.owner, get("/api/calendar/trash"));
        assertThat(ids(trash, "$.items[*].id")).containsExactly(id);
        String revision = trash.read("$.items[0].revision").toString();
        call(t.guest, post("/api/calendar/trash/{id}/restore", id).param("revision", revision), 404);
        call(t.owner, post("/api/calendar/trash/{id}/restore", id).param("revision", revision), 204);
        assertThat(read(t.owner, get("/api/calendar/trash")).<List<?>>read("$.items")).isEmpty();
        assertThat(ids(search(t.owner, "personal", title), "$.items[*].id")).containsExactly(id, sibling);
        assertThat(read(t.owner, get(repeat)).read("$.count", Integer.class)).isEqualTo(2);
        assertThat(read(t.owner, get(extra)).<List<Integer>>read("$.extraMinutes")).containsExactly(30);
        var restoredInbox = read(t.guest, get(inbox));
        assertThat(ids(restoredInbox, "$[*].id")).containsExactly(invitation);
        assertThat(restoredInbox.read("$[0].reply", String.class)).isEqualTo("ACCEPTED");
        assertThat(reminders.sendDueReminders(day.atTime(13, 30))).isOne();
        assertThat(reminders.sendDueReminders(day.atTime(13, 30))).isZero();
        assertThat(read(t.owner, get("/api/notifications")).read("$.unreadCount", Integer.class)).isOne();
        assertThat(read(t.guest, get("/api/notifications")).read("$.unreadCount", Integer.class)).isZero();
    }

    @Test
    void privateDetailsStayWithOwnerAcrossTeamCalendarSearchAndRepeatView() throws Exception {
        var t = team("privacy");
        String title = "Review details", memo = "Owner note", url = "https://example.test/meeting";
        var fields = Map.of("title", title, "date", "2031-08-14", "startTime", "10:00", "memo", memo,
                "memoShared", false, "address", "Room A", "meetingUrl", url, "eventColor", "teal");
        var event = JsonPath.parse(call(t.owner, body(post("/api/schedules"), fields), 201));
        long id = event.read("$.id", Long.class);
        String month = "/api/teams/calendar?month=2031-08";
        String row = "$.members[*].schedules[*]";
        var shared = read(t.guest, get(month)).<List<Map<String, Object>>>read(row);
        assertThat(shared).singleElement().satisfies(s -> {
            assertThat(s).containsEntry("title", title).containsEntry("meetingUrl", url).containsEntry("eventColor", "teal");
            assertThat(s.get("memo")).isNull();
        });
        assertThat(ids(search(t.guest, "team", title), "$.items[*].id")).containsExactly(id);

        // A teammate who saw this ID while it was public must not recover private details from another feature.
        var changed = new java.util.HashMap<String, Object>(fields);
        changed.put("revision", event.read("$.revision", Long.class));
        changed.put("privateToMe", true);
        changed.put("memoShared", true);
        call(t.owner, body(put("/api/schedules/{id}", id), changed), 200);
        assertThat(read(t.owner, get("/api/calendar/repeat/{id}", id)).<Map<String, Object>>read("$.schedule"))
                .containsEntry("memo", memo).containsEntry("meetingUrl", url).containsEntry("eventColor", "teal");
        var hidden = read(t.guest, get(month)).<List<Map<String, Object>>>read(row);
        assertThat(hidden).singleElement().satisfies(s -> {
            assertThat(s).containsEntry("title", "비공개 일정").containsEntry("privateToMe", true);
            for (String field : List.of("id", "memo", "meetingUrl", "address", "eventColor")) {
                assertThat(s.get(field)).as(field).isNull();
            }
        });
        assertThat(ids(search(t.owner, "team", title), "$.items[*].id")).containsExactly(id);
        assertThat(search(t.guest, "team", title).<List<?>>read("$.items")).isEmpty();
        call(t.guest, get("/api/calendar/repeat/{id}", id), 404);
    }
}
