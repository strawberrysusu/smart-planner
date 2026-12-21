package com.planner.team;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
class TeamSharingApiTests {

    @Autowired
    private MockMvc mvc;

    private String createTeam(MockHttpSession session, String name) throws Exception {
        String body = mvc.perform(post("/api/teams").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.team.inviteCode");
    }

    private void join(MockHttpSession session, String code) throws Exception {
        mvc.perform(post("/api/teams/join").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isOk());
    }

    private void seedList(MockHttpSession session, String id, String title, String taskTitle, String notes)
            throws Exception {
        mvc.perform(post("/api/tasks/lists").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + id + "\",\"title\":\"" + title + "\",\"color\":\"primary\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + id + "-task\",\"listId\":\"" + id + "\",\"title\":\"" + taskTitle
                                + "\",\"notes\":\"" + notes + "\",\"dueDate\":\"2030-12-20\",\"layer\":\"focus\","
                                + "\"spoons\":1,\"completed\":false,\"starred\":false,\"createdAt\":1,\"subtasks\":[]}"))
                .andExpect(status().isCreated());
    }

    private void shareList(MockHttpSession session, String id, boolean shared) throws Exception {
        mvc.perform(put("/api/tasks/lists/" + id + "/share").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"shared\":" + shared + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shared").value(shared));
    }

    private void shareGoals(MockHttpSession session, boolean shared) throws Exception {
        mvc.perform(put("/api/goals/share").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"shared\":" + shared + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shared").value(shared));
    }

    @Test
    void listsAndGoalsAreSharedOnlyWhileEnabled() throws Exception {
        MockHttpSession leader = TestAccounts.surveyed(mvc, "share-leader@example.com", "리더", "STUDENT", "TEAM");
        MockHttpSession member = TestAccounts.surveyed(mvc, "share-member@example.com", "멤버", "STUDENT", "TEAM");
        join(member, createTeam(leader, "공유 팀"));

        mvc.perform(get("/api/tasks").session(member).header(HEADER, "fetch"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/goals").session(member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shared").value(false));

        seedList(member, "list-shared", "공유 목록", "공유 할 일", "비밀 메모");
        seedList(member, "list-private", "개인 목록", "개인 할 일", "개인 메모");
        mvc.perform(post("/api/goals").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"공유 목표\",\"requestId\":\"share-goal-1\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/tasks").session(member).header(HEADER, "fetch"))
                .andExpect(jsonPath("$.lists[0].shared").value(false));

        shareList(member, "list-shared", true);
        shareGoals(member, true);

        mvc.perform(get("/api/tasks").session(member).header(HEADER, "fetch"))
                .andExpect(jsonPath("$.lists[0].id").value("list-shared"))
                .andExpect(jsonPath("$.lists[0].shared").value(true))
                .andExpect(jsonPath("$.lists[1].shared").value(false));
        mvc.perform(get("/api/goals").session(member))
                .andExpect(jsonPath("$.shared").value(true));

        String seen = mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[1].taskLists.length()").value(1))
                .andExpect(jsonPath("$.members[1].taskLists[0].title").value("공유 목록"))
                .andExpect(jsonPath("$.members[1].taskLists[0].tasks[0].title").value("공유 할 일"))
                .andExpect(jsonPath("$.members[1].goals.length()").value(1))
                .andExpect(jsonPath("$.members[1].goals[0].title").value("공유 목표"))
                .andReturn().getResponse().getContentAsString();
        assertThat(seen).doesNotContain("개인 목록").doesNotContain("개인 할 일")
                .doesNotContain("비밀 메모").doesNotContain("개인 메모");

        shareList(member, "list-shared", false);
        shareGoals(member, false);
        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(leader))
                .andExpect(jsonPath("$.members[1].taskLists.length()").value(0))
                .andExpect(jsonPath("$.members[1].goals.length()").value(0));
    }

    @Test
    void archivedTasksAreHiddenFromSharedLists() throws Exception {
        MockHttpSession leader = TestAccounts.surveyed(mvc, "share-archive-leader@example.com", "리더", "STUDENT", "TEAM");
        MockHttpSession member = TestAccounts.surveyed(mvc, "share-archive-member@example.com", "멤버", "STUDENT", "TEAM");
        join(member, createTeam(leader, "보관 공유 팀"));
        seedList(member, "list-shared", "공유 목록", "활성 할 일", "");
        mvc.perform(post("/api/tasks").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"archived-task\",\"listId\":\"list-shared\",\"title\":\"보관한 할 일\","
                                + "\"notes\":\"\",\"dueDate\":\"2030-12-20\",\"layer\":\"focus\",\"spoons\":1,"
                                + "\"completed\":false,\"starred\":false,\"createdAt\":1,\"subtasks\":[],"
                                + "\"archivedAt\":1700000002,\"archiveReason\":\"overdue\"}"))
                .andExpect(status().isCreated());
        shareList(member, "list-shared", true);

        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[1].taskLists[0].title").value("공유 목록"))
                .andExpect(jsonPath("$.members[1].taskLists[0].tasks.length()").value(1))
                .andExpect(jsonPath("$.members[1].taskLists[0].tasks[0].title").value("활성 할 일"));
    }

    @Test
    void sharingNeedsOwnershipHeaderAndAChoice() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "share-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "share-other@example.com", "남", "STUDENT", "SOLO");
        seedList(owner, "list-mine", "내 목록", "내 할 일", "");

        mvc.perform(put("/api/tasks/lists/list-mine/share").session(owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"shared\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/tasks/lists/list-mine/share").session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/tasks/lists/list-mine/share").session(other).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"shared\":true}"))
                .andExpect(status().isNotFound());

        mvc.perform(put("/api/goals/share").session(owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"shared\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/goals/share").session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

}
