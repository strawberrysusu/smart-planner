package com.planner.activity;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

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
class ActivityApiTests {

    @Autowired
    private MockMvc mvc;

    @Test
    void recordsScheduleTaskAndTeamChangesAndPaginatesWithCursor() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "activity-me@example.com", "기록", "STUDENT", "TEAM");
        String created = mvc.perform(post("/api/schedules").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-01\",\"startTime\":\"10:00\",\"title\":\"치과\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long scheduleId = ((Number) JsonPath.read(created, "$.id")).longValue();

        mvc.perform(put("/api/schedules/" + scheduleId).session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-01\",\"startTime\":\"11:00\",\"title\":\"치과 예약\","
                                + "\"revision\":0,\"privateToMe\":false}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/schedules/" + scheduleId).session(me).header(HEADER, "fetch")
                        .param("revision", "1"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/calendar/trash/" + scheduleId + "/restore").session(me).header(HEADER, "fetch")
                        .param("revision", "2"))
                .andExpect(status().isNoContent());

        mvc.perform(post("/api/tasks/lists").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"list-a\",\"title\":\"할일 목록\",\"color\":\"primary\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/tasks").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"task-a\",\"listId\":\"list-a\",\"title\":\"보고서\",\"notes\":\"\","
                                + "\"dueDate\":null,\"layer\":\"focus\",\"spoons\":1,\"completed\":false,"
                                + "\"starred\":false,\"createdAt\":1,\"subtasks\":[]}"))
                .andExpect(status().isCreated());
        mvc.perform(put("/api/tasks/task-a").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"revision\":0,\"id\":\"task-a\",\"listId\":\"list-a\",\"title\":\"보고서 마무리\","
                                + "\"notes\":\"\",\"dueDate\":null,\"layer\":\"focus\",\"spoons\":1,"
                                + "\"completed\":false,\"starred\":false,\"createdAt\":1,\"subtasks\":[]}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/tasks/task-a").session(me).header(HEADER, "fetch").param("revision", "1"))
                .andExpect(status().isNoContent());

        mvc.perform(post("/api/teams").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"기록 팀\"}"))
                .andExpect(status().isCreated());

        String body = mvc.perform(get("/api/activity").session(me).param("limit", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(9))
                .andExpect(jsonPath("$.items[0].category").value("TEAM"))
                .andExpect(jsonPath("$.items[0].action").value("CREATED"))
                .andReturn().getResponse().getContentAsString();
        List<String> categories = JsonPath.read(body, "$.items[*].category");
        assertThat(categories).containsExactly("TEAM", "TASK", "TASK", "TASK", "TASK",
                "SCHEDULE", "SCHEDULE", "SCHEDULE", "SCHEDULE");
        assertThat(body).contains("치과 예약").contains("보고서").contains("기록 팀");

        mvc.perform(get("/api/activity").session(me).param("category", "schedule"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(4))
                .andExpect(jsonPath("$.items[0].action").value("RESTORED"))
                .andExpect(jsonPath("$.items[3].action").value("CREATED"));

        var first = mvc.perform(get("/api/activity").session(me).param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andReturn().getResponse().getContentAsString();
        long cursor = ((Number) JsonPath.read(first, "$.nextBefore")).longValue();
        String second = mvc.perform(get("/api/activity").session(me).param("limit", "2").param("before", "" + cursor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andReturn().getResponse().getContentAsString();
        List<Number> firstIds = JsonPath.read(first, "$.items[*].id");
        List<Number> secondIds = JsonPath.read(second, "$.items[*].id");
        assertThat(secondIds).doesNotContainAnyElementsOf(firstIds);
    }

    @Test
    void feedIsPrivateAndRejectsBadPagingInput() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "activity-private@example.com", "나", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "activity-other@example.com", "남", "STUDENT", "SOLO");
        mvc.perform(post("/api/schedules").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-02\",\"startTime\":\"09:00\",\"title\":\"비밀 제목\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/activity").session(other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(get("/api/activity")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/activity").session(me).param("limit", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/activity").session(me).param("before", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/activity").session(me).param("category", "NOPE")).andExpect(status().isBadRequest());
    }

    @Test
    void joinAndLeaveAreRecordedForTheActingMember() throws Exception {
        MockHttpSession leader = TestAccounts.surveyed(mvc, "activity-leader@example.com", "팀장", "STUDENT", "TEAM");
        MockHttpSession member = TestAccounts.surveyed(mvc, "activity-member@example.com", "팀원", "STUDENT", "TEAM");
        String team = mvc.perform(post("/api/teams").session(leader).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"활동 팀\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(team, "$.team.inviteCode");
        mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/teams/leave").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teamId\":" + ((Number) JsonPath.read(team, "$.team.id")).longValue() + "}"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/activity").session(member).param("category", "TEAM"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].action").value("LEFT"))
                .andExpect(jsonPath("$.items[1].action").value("JOINED"));
    }

}
