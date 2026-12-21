package com.planner.calendar;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ScheduleDetailsApiTests {
    private static final String API = "/api/schedules/range";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    @Autowired MockMvc mvc;

    private MockHttpSession account(String key) throws Exception {
        return TestAccounts.surveyed(mvc, "details-" + key + "@example.com", "테스트", "STUDENT", "TEAM");
    }
    private ResultActions send(MockHttpServletRequestBuilder method, MockHttpSession user, Map<String, ?> body) throws Exception {
        return mvc.perform(method.session(user).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body)));
    }
    private Map<String, Object> base() {
        return new LinkedHashMap<>(Map.of("date", "2031-04-21", "startTime", "10:00", "title", "sync", "privateToMe", false));
    }
    private Map<String, Object> details() {
        var body = base();
        body.putAll(Map.of("memo", "owner-note", "address", "room-007", "meetingUrl", "https://meet.example.org/a?x=1", "eventColor", "teal"));
        return body;
    }
    private String create(MockHttpSession user) throws Exception {
        String out = send(post(API), user, details()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.memoShared").value(false)).andReturn().getResponse().getContentAsString();
        return JsonPath.read(out, "$.id").toString();
    }
    private String teamView(MockHttpSession user) throws Exception {
        return mvc.perform(get("/api/teams/calendar").session(user).param("month", "2031-04"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test void legacyWritesPreserveDetailsAndExplicitEmptyValuesRemoveThem() throws Exception {
        var owner = account("legacy");
        String path = "/api/schedules/" + create(owner);
        var old = base(); old.put("revision", 0); old.put("title", "changed");
        send(put(path), owner, old).andExpect(status().isOk()).andExpect(jsonPath("$.memo").value("owner-note"))
                .andExpect(jsonPath("$.address").value("room-007")).andExpect(jsonPath("$.eventColor").value("teal"))
                .andExpect(jsonPath("$.meetingUrl").value("https://meet.example.org/a?x=1"));
        mvc.perform(get("/api/calendar").session(owner).param("month", "2031-04"))
                .andExpect(jsonPath("$.schedules[0].memo").value("owner-note"));
        old.put("memo", ""); old.put("eventColor", ""); old.put("address", ""); old.put("meetingUrl", "");
        send(put(path), owner, old).andExpect(status().isConflict());
        old.put("revision", 1);
        send(put(path), owner, old).andExpect(status().isOk()).andExpect(jsonPath("$.memo").isEmpty())
                .andExpect(jsonPath("$.address").isEmpty()).andExpect(jsonPath("$.eventColor").isEmpty())
                .andExpect(jsonPath("$.meetingUrl").isEmpty());
    }

    @Test void teamUsesExplicitMemoOptInAndNeverLeaksPrivateDetails() throws Exception {
        var owner = account("owner"); var teammate = account("peer");
        var team = send(post("/api/teams"), owner, Map.of("name", "sync-team")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(team, "$.team.inviteCode");
        send(post("/api/teams/join"), teammate, Map.of("inviteCode", code)).andExpect(status().isOk());
        String path = API + "/" + create(owner);
        assertThat(teamView(teammate)).contains("room-007", "https://meet.example.org/a?x=1", "teal").doesNotContain("owner-note");
        var update = base(); update.put("revision", 0); update.put("memoShared", true);
        send(put(path), teammate, update).andExpect(status().isNotFound());
        send(put(path), owner, update).andExpect(status().isOk());
        assertThat(teamView(teammate)).contains("owner-note");
        update.put("revision", 1); update.put("privateToMe", true);
        send(put(path), owner, update).andExpect(status().isOk());
        assertThat(teamView(teammate)).doesNotContain("owner-note", "room-007", "https://meet.example.org/a?x=1", "teal", "\"title\":\"sync\"");
        assertThat(teamView(owner)).doesNotContain("owner-note", "room-007", "https://meet.example.org/a?x=1", "teal", "\"title\":\"sync\"");
    }

    @Test void unsafeUrlsInvalidColorsAndOversizeFieldsAreRejected() throws Exception {
        var user = account("invalid");
        for (String bad : new String[] { "javascript:void(0)", "data:text/plain,a", "//example.org", "http://example.org", "https://a:b@example.org", "https:///missing", "https://example.org:99999", "https://exa mple.org" }) {
            var body = base(); body.put("meetingUrl", bad);
            send(post(API), user, body).andExpect(status().isBadRequest());
        }
        for (var entry : Map.of("memo", "x".repeat(2001), "address", "x".repeat(301), "eventColor", "invalid").entrySet()) {
            var body = base(); body.put(entry.getKey(), entry.getValue());
            send(post(API), user, body).andExpect(status().isBadRequest());
        }
    }
}
