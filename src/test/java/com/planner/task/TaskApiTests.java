package com.planner.task;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.planner.auth.LoginSession;
import com.planner.common.RuleException;
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class TaskApiTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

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
                                 "dueDate":"2026-12-15","dueTime":"10:15","layer":"focus","spoons":1.5,"completed":false,
                                 "starred":true,"createdAt":1700000001,
                                 "subtasks":[{"id":"st-1","title":"초안 쓰기","completed":false}]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.revision").value(0))
                .andExpect(jsonPath("$.id").value("task-1"))
                .andExpect(jsonPath("$.dueDate").value("2026-12-15"))
                .andExpect(jsonPath("$.subtasks[0].title").value("초안 쓰기"));

        mvc.perform(get("/api/tasks").session(session).header(HEADER, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lists.length()").value(1))
                .andExpect(jsonPath("$.lists[0].id").value("list-focus"))
                .andExpect(jsonPath("$.tasks.length()").value(1))
                .andExpect(jsonPath("$.tasks[0].title").value("제안서 정리"))
                .andExpect(jsonPath("$.tasks[0].dueTime").value("10:15"))
                .andExpect(jsonPath("$.tasks[0].starredAt").isNumber())
                .andExpect(jsonPath("$.tasks[0].starred").value(true));

        mvc.perform(put("/api/tasks/task-1")
                        .session(session)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"revision":0,"id":"task-1","listId":"list-focus","title":"제안서 마무리","notes":"",
                                 "dueDate":null,"layer":"collab","spoons":2,"completed":true,
                                 "starred":false,"createdAt":1700000001,"subtasks":[]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.title").value("제안서 마무리"))
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.dueTime").doesNotExist())
                .andExpect(jsonPath("$.starredAt").doesNotExist())
                .andExpect(jsonPath("$.dueDate").doesNotExist());

        mvc.perform(put("/api/tasks/task-1").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"revision":0,"listId":"list-focus","title":"이전 화면"}
                                """))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/tasks/task-1").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"listId":"list-focus","title":"이전 화면"}
                                """))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/tasks/task-1").session(session).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/tasks/task-1?revision=0").session(session).header(HEADER, "fetch"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/tasks").session(session).header(HEADER, "fetch"))
                .andExpect(jsonPath("$.tasks[0].revision").value(1))
                .andExpect(jsonPath("$.tasks[0].title").value("제안서 마무리"));

        mvc.perform(delete("/api/tasks/task-1?revision=1").session(session).header(HEADER, "fetch"))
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
        mvc.perform(post("/api/tasks").session(other).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"task-x","listId":"list-owner","title":"침입","dueDate":null,
                                 "layer":"focus","spoons":1,"completed":false,"starred":false,
                                 "createdAt":1,"subtasks":[]}
                                """))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/tasks/task-owner").session(other).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"task-owner","listId":"list-owner","title":"바꾸기","dueDate":null,
                                 "layer":"focus","spoons":1,"completed":false,"starred":false,
                                 "createdAt":1,"subtasks":[]}
                                """))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/tasks").session(other).header(HEADER, "fetch"))
                .andExpect(jsonPath("$.lists.length()").value(0))
                .andExpect(jsonPath("$.tasks.length()").value(0));
    }

    @Test
    void deletingAListDeletesItsTasks() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-api-e@example.com", "목록지움");
        createList(session, "list-temp");
        createList(session, "list-keep");
        mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"task-temp","listId":"list-temp","title":"같이 지워짐","dueDate":null,
                                 "layer":"focus","spoons":1,"completed":false,"starred":false,
                                 "createdAt":1,"subtasks":[]}
                                """))
                .andExpect(status().isCreated());

        // 다른 기기에서 넣은 할 일을 모르는 화면(0개)이나 개수를 보내지 않는 예전 화면에서는 지우지 않는다.
        for (String shown : new String[] { "?taskCount=0", "" }) {
            mvc.perform(delete("/api/tasks/lists/list-temp" + shown).session(session).header(HEADER, "fetch"))
                    .andExpect(status().isConflict());
        }
        mvc.perform(get("/api/tasks").session(session).header(HEADER, "fetch"))
                .andExpect(jsonPath("$.lists.length()").value(2))
                .andExpect(jsonPath("$.tasks.length()").value(1));

        mvc.perform(delete("/api/tasks/lists/list-temp?taskCount=1").session(session).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/tasks/lists/list-keep?taskCount=0").session(session).header(HEADER, "fetch"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("마지막 할 일 목록은 지울 수 없어요."));
        mvc.perform(get("/api/tasks").session(session).header(HEADER, "fetch"))
                .andExpect(jsonPath("$.lists.length()").value(1))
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

        mvc.perform(get("/api/tasks").session(session).header(HEADER, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks[0].archiveReason").value("overdue"));

        mvc.perform(put("/api/tasks/task-1").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"revision":0,"id":"task-1","listId":"list-focus","title":"보고서","notes":"","dueDate":"2026-12-10",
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

    @Test
    void anArchivedTaskNeedsAReason() throws Exception {
        var session = TestAccounts.signUpAndLogin(mvc, "task-archive-empty@example.com", "보관");
        createList(session, "work");
        mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"listId":"work","title":"보관","archivedAt":2}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidDueTimes() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-time@example.com", "시간");
        createList(session, "list-focus");
        for (String time : new String[] { "10:01", "24:00", "09:60" }) {
            mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON).content("""
                                {"listId":"list-focus","title":"시간","dueDate":"2027-01-01","dueTime":"%s"}
                                """.formatted(time)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void aDueDateOutsideTheUsableYearsIsRejected() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-api-year@example.com", "연도");
        createList(session, "list-focus");
        for (String date : new String[] { "1899-12-31", "3000-01-01", "+999999999-01-01", "0001-01-01" }) {
            mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"listId\":\"list-focus\",\"title\":\"범위 밖\",\"dueDate\":\"" + date + "\"}"))
                    .andExpect(status().isBadRequest());
        }
        for (String date : new String[] { "1900-01-01", "2999-12-31" }) {
            mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"listId\":\"list-focus\",\"title\":\"범위 안\",\"dueDate\":\"" + date + "\"}"))
                    .andExpect(status().isCreated());
        }
    }

    @Test
    void aStoredOutOfRangeDueDateDoesNotBlockOtherEdits() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-api-old-year@example.com", "옛연도");
        createList(session, "list-focus");
        mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"task-old-year\",\"listId\":\"list-focus\",\"title\":\"옛 날짜\"}"))
                .andExpect(status().isCreated());
        jdbc.update("update tasks set due_date = date '0226-12-09' where client_key = 'task-old-year'");
        mvc.perform(put("/api/tasks/task-old-year").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"revision\":0,\"listId\":\"list-focus\",\"title\":\"옛 날짜\",\"starred\":true,\"dueDate\":\"0226-12-09\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void theRestoredMarkStaysWithoutArchiving() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-api-restored@example.com", "복원");
        createList(session, "list-focus");
        mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"task-r\",\"listId\":\"list-focus\",\"title\":\"복원\",\"archiveReason\":\"restored\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/tasks").session(session).header(HEADER, "fetch"))
                .andExpect(jsonPath("$.tasks[0].archiveReason").value("restored"))
                .andExpect(jsonPath("$.tasks[0].archivedAt").doesNotExist());
    }

    @Test
    void aCreationStillCommittingKeepsItsListFromBeingDeleted(@Autowired TaskService tasks,
            @Autowired TransactionTemplate transactions) throws Exception {
        var session = TestAccounts.signUpAndLogin(mvc, "task-list-race@example.com", "목록");
        createList(session, "work");
        createList(session, "rest");
        Long user = (Long) session.getAttribute(LoginSession.USER_ID);
        var created = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var creation = pool.submit(() -> transactions.executeWithoutResult(tx -> {
                tasks.createTask(user, new TaskResponses.TaskRequest("pending", "work", "처리 중", null, null,
                        null, null, null, null, null, null, null, null, null, null));
                created.countDown();
                try {
                    commit.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
            }));
            assertThat(created.await(5, TimeUnit.SECONDS)).isTrue();
            var deletion = pool.submit(() -> tasks.deleteList(user, "work", 0L));
            try {
                deletion.get(500, TimeUnit.MILLISECONDS);
            } catch (java.util.concurrent.TimeoutException expected) {
                // 삭제가 회원 잠금에서 기다리면 먼저 생성 트랜잭션을 끝낸다.
            } finally {
                commit.countDown();
            }
            creation.get(5, TimeUnit.SECONDS);
            assertThatThrownBy(() -> deletion.get(5, TimeUnit.SECONDS)).hasCauseInstanceOf(RuleException.class);
            var board = tasks.board(user);
            assertThat(board.lists()).hasSize(2);
            assertThat(board.tasks()).hasSize(1);
        } finally {
            commit.countDown();
            pool.shutdownNow();
        }
    }

    private void createList(MockHttpSession session, String id) throws Exception {
        mvc.perform(post("/api/tasks/lists").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + id + "\",\"title\":\"목록\",\"color\":\"primary\"}"))
                .andExpect(status().isCreated());
    }

}
