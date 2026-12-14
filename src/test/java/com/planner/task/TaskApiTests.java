package com.planner.task;

import static com.planner.support.TestAccounts.HEADER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

import com.planner.support.TestAccounts;

// 할 일 저장 API 를 확인한다. 할 일은 회원마다 따로 저장되고, 목록을 지우면 그 안의 할 일도 함께 지워져야 한다
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class TaskApiTests {

    @Autowired
    private MockMvc mvc;

    @Test
    void savesTasksAndSubtasksOnTheServer() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-api-a@example.com", "할일");

        mvc.perform(post("/api/tasks/lists")
                        .session(session)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"list-focus\",\"title\":\"내 업무\",\"color\":\"primary\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("list-focus"))
                .andExpect(jsonPath("$.title").value("내 업무"));

        mvc.perform(post("/api/tasks")
                        .session(session)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"task-1","listId":"list-focus","title":"제안서 정리","notes":"최신 지표로",
                                 "dueDate":"2026-12-15","layer":"focus","spoons":1.5,"completed":false,
                                 "starred":true,"createdAt":1700000001,
                                 "subtasks":[{"id":"st-1","title":"초안 쓰기","completed":false}]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("task-1"))
                .andExpect(jsonPath("$.dueDate").value("2026-12-15"))
                .andExpect(jsonPath("$.subtasks[0].title").value("초안 쓰기"));

        mvc.perform(get("/api/tasks").session(session).header(HEADER, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lists.length()").value(1))
                .andExpect(jsonPath("$.lists[0].id").value("list-focus"))
                .andExpect(jsonPath("$.tasks.length()").value(1))
                .andExpect(jsonPath("$.tasks[0].title").value("제안서 정리"))
                .andExpect(jsonPath("$.tasks[0].starred").value(true));

        mvc.perform(put("/api/tasks/task-1")
                        .session(session)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"task-1","listId":"list-focus","title":"제안서 마무리","notes":"",
                                 "dueDate":null,"layer":"collab","spoons":2,"completed":true,
                                 "starred":false,"createdAt":1700000001,"subtasks":[]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("제안서 마무리"))
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.dueDate").doesNotExist());

        mvc.perform(delete("/api/tasks/task-1").session(session).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/tasks").session(session).header(HEADER, "fetch"))
                .andExpect(jsonPath("$.tasks.length()").value(0));
    }

    @Test
    void theSameKeyDoesNotCreateTwoTasks() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-api-b@example.com", "중복");
        createList(session, "list-focus");
        String body = """
                {"id":"task-same","listId":"list-focus","title":"한 번만","dueDate":"2026-12-15",
                 "layer":"focus","spoons":1,"completed":false,"starred":false,"createdAt":1,"subtasks":[]}
                """;
        mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(get("/api/tasks").session(session).header(HEADER, "fetch"))
                .andExpect(jsonPath("$.tasks.length()").value(1));
    }

    @Test
    void anotherMembersListAndTaskAreNotReachable() throws Exception {
        MockHttpSession owner = TestAccounts.signUpAndLogin(mvc, "task-api-c@example.com", "주인");
        createList(owner, "list-owner");
        mvc.perform(post("/api/tasks").session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"task-owner","listId":"list-owner","title":"내 할 일","dueDate":null,
                                 "layer":"focus","spoons":1,"completed":false,"starred":false,
                                 "createdAt":1,"subtasks":[]}
                                """))
                .andExpect(status().isCreated());

        MockHttpSession other = TestAccounts.signUpAndLogin(mvc, "task-api-d@example.com", "남");
        // 남의 목록에는 할 일을 넣을 수 없다
        mvc.perform(post("/api/tasks").session(other).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"task-x","listId":"list-owner","title":"침입","dueDate":null,
                                 "layer":"focus","spoons":1,"completed":false,"starred":false,
                                 "createdAt":1,"subtasks":[]}
                                """))
                .andExpect(status().isBadRequest());
        // 남의 할 일은 고칠 수 없다 (없는 것처럼 404)
        mvc.perform(put("/api/tasks/task-owner").session(other).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"task-owner","listId":"list-owner","title":"바꾸기","dueDate":null,
                                 "layer":"focus","spoons":1,"completed":false,"starred":false,
                                 "createdAt":1,"subtasks":[]}
                                """))
                .andExpect(status().isNotFound());
        // 남의 목록·할 일은 목록에 보이지 않는다
        mvc.perform(get("/api/tasks").session(other).header(HEADER, "fetch"))
                .andExpect(jsonPath("$.lists.length()").value(0))
                .andExpect(jsonPath("$.tasks.length()").value(0));
    }

    @Test
    void deletingAListDeletesItsTasks() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-api-e@example.com", "목록지움");
        createList(session, "list-temp");
        mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"task-temp","listId":"list-temp","title":"같이 지워짐","dueDate":null,
                                 "layer":"focus","spoons":1,"completed":false,"starred":false,
                                 "createdAt":1,"subtasks":[]}
                                """))
                .andExpect(status().isCreated());

        mvc.perform(delete("/api/tasks/lists/list-temp").session(session).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/tasks").session(session).header(HEADER, "fetch"))
                .andExpect(jsonPath("$.lists.length()").value(0))
                .andExpect(jsonPath("$.tasks.length()").value(0));
    }

    @Test
    void aBlankTitleIsRejected() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-api-f@example.com", "빈제목");
        createList(session, "list-focus");
        mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"task-blank","listId":"list-focus","title":"   ","dueDate":null,
                                 "layer":"focus","spoons":1,"completed":false,"starred":false,
                                 "createdAt":1,"subtasks":[]}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void archivedTasksStayInTheBoardAndCanBeRestored() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-api-g@example.com", "보관함");
        createList(session, "list-focus");
        String taskJson = """
                {"id":"task-1","listId":"list-focus","title":"보고서","notes":"","dueDate":"2026-12-10",
                 "layer":"focus","spoons":1,"completed":false,"starred":false,"createdAt":1700000001,
                 "subtasks":[],"archivedAt":1700000002,"archiveReason":"overdue"}
                """;
        mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(taskJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.archivedAt").value(1700000002))
                .andExpect(jsonPath("$.archiveReason").value("overdue"));

        // 보관한 일도 목록에서 사라지지 않고 그대로 돌려준다 (화면이 보관함에 보여 줄 수 있게)
        mvc.perform(get("/api/tasks").session(session).header(HEADER, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks[0].archiveReason").value("overdue"));

        // archivedAt 을 빼면 보관이 풀린다 (복원)
        mvc.perform(put("/api/tasks/task-1").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"task-1","listId":"list-focus","title":"보고서","notes":"","dueDate":"2026-12-10",
                                 "layer":"focus","spoons":1,"completed":false,"starred":false,"createdAt":1700000001,
                                 "subtasks":[]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archivedAt").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.archiveReason").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void anUnknownArchiveReasonIsRejected() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-api-h@example.com", "이상보관");
        createList(session, "list-focus");
        mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"task-1","listId":"list-focus","title":"보고서","notes":"","dueDate":"2026-12-10",
                                 "layer":"focus","spoons":1,"completed":false,"starred":false,"createdAt":1,
                                 "subtasks":[],"archivedAt":2,"archiveReason":"somewhere"}
                                """))
                .andExpect(status().isBadRequest());
    }

    private void createList(MockHttpSession session, String id) throws Exception {
        mvc.perform(post("/api/tasks/lists").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + id + "\",\"title\":\"목록\",\"color\":\"primary\"}"))
                .andExpect(status().isCreated());
    }

}
