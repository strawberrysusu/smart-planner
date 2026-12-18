package com.planner.pagination;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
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
import com.planner.auth.LoginSession;
import com.planner.notification.Notification;
import com.planner.notification.NotificationRepository;
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class PaginationApiTests {

    @Autowired MockMvc mvc;
    @Autowired NotificationRepository notifications;

    private long userId(MockHttpSession session) {
        return ((Number) session.getAttribute(LoginSession.USER_ID)).longValue();
    }

    @Test
    void notificationHistoryUsesStableCursorAndBellReportsMore() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "page-noti@example.com", "알림", "STUDENT", "SOLO");
        long id = userId(me);
        LocalDateTime at = LocalDateTime.of(2030, 12, 1, 9, 0);
        for (int n = 1; n <= 5; n++) {
            notifications.save(new Notification(id, null, "알림 " + n, at.plusMinutes(n)));
        }

        String first = mvc.perform(get("/api/notifications/history").session(me).param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].message").value("알림 5"))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andReturn().getResponse().getContentAsString();
        long newest = ((Number) JsonPath.read(first, "$.items[0].id")).longValue();
        long cursor = ((Number) JsonPath.read(first, "$.nextBefore")).longValue();
        assertThat(JsonPath.<List<String>>read(first, "$.items[*].message")).containsExactly("알림 5", "알림 4");

        mvc.perform(post("/api/notifications/read").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[" + newest + "]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasMore").value(false));

        String second = mvc.perform(get("/api/notifications/history").session(me)
                        .param("before", "" + cursor).param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].message").value("알림 3"))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andReturn().getResponse().getContentAsString();
        long next = ((Number) JsonPath.read(second, "$.nextBefore")).longValue();
        mvc.perform(get("/api/notifications/history").session(me).param("before", "" + next).param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].message").value("알림 1"))
                .andExpect(jsonPath("$.hasMore").value(false))
                .andExpect(jsonPath("$.nextBefore").doesNotExist());

        mvc.perform(get("/api/notifications").session(me).param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.hasMore").value(true));
        mvc.perform(get("/api/notifications").session(me).param("limit", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/notifications").session(me).param("limit", "101")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/notifications/history").session(me).param("before", "0"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void taskBoardCanBePagedWithoutChangingLegacyFullRead() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "page-task@example.com", "할일", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "page-task-other@example.com", "남", "STUDENT", "SOLO");
        mvc.perform(post("/api/tasks/lists").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"page-list\",\"title\":\"목록\",\"color\":\"primary\"}"))
                .andExpect(status().isCreated());
        for (int n = 1; n <= 5; n++) {
            mvc.perform(post("/api/tasks").session(me).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"id\":\"page-task-" + n + "\",\"listId\":\"page-list\","
                                    + "\"title\":\"할 일 " + n + "\",\"notes\":\"\",\"dueDate\":null,"
                                    + "\"layer\":\"focus\",\"spoons\":1,\"completed\":false,"
                                    + "\"starred\":false,\"createdAt\":1,\"subtasks\":[]}"))
                    .andExpect(status().isCreated());
        }

        mvc.perform(get("/api/tasks").session(me).param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lists.length()").value(1))
                .andExpect(jsonPath("$.tasks.length()").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.tasks[0].id").value("page-task-1"))
                .andExpect(jsonPath("$.tasks[1].id").value("page-task-2"));
        mvc.perform(get("/api/tasks").session(me).param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks[0].id").value("page-task-3"))
                .andExpect(jsonPath("$.tasks[1].id").value("page-task-4"))
                .andExpect(jsonPath("$.hasMore").value(true));
        mvc.perform(get("/api/tasks").session(me).param("page", "2").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks.length()").value(1))
                .andExpect(jsonPath("$.tasks[0].id").value("page-task-5"))
                .andExpect(jsonPath("$.hasMore").value(false));
        mvc.perform(get("/api/tasks").session(me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasks.length()").value(5))
                .andExpect(jsonPath("$.hasMore").value(false));
        mvc.perform(get("/api/tasks").session(me).param("page", "-1")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/tasks").session(me).param("size", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/tasks").session(me).param("size", "201")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/tasks").session(other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lists.length()").value(0))
                .andExpect(jsonPath("$.tasks.length()").value(0));
    }

    @Test
    void largeCalendarCanBePagedAndRejectsBadBounds() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "page-cal@example.com", "달력", "STUDENT", "SOLO");
        for (int n = 1; n <= 5; n++) {
            mvc.perform(post("/api/schedules").session(me).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"date\":\"2030-12-0" + n + "\",\"startTime\":\"09:00\",\"title\":\"일정 "
                                    + n + "\"}"))
                    .andExpect(status().isCreated());
        }
        mvc.perform(get("/api/calendar").session(me).param("month", "2030-12").param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedules.length()").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.schedules[0].title").value("일정 1"))
                .andExpect(jsonPath("$.schedules[1].title").value("일정 2"));
        mvc.perform(get("/api/calendar").session(me).param("month", "2030-12").param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedules[0].title").value("일정 3"))
                .andExpect(jsonPath("$.schedules[1].title").value("일정 4"))
                .andExpect(jsonPath("$.hasMore").value(true));
        mvc.perform(get("/api/calendar").session(me).param("month", "2030-12").param("page", "2").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedules.length()").value(1))
                .andExpect(jsonPath("$.schedules[0].title").value("일정 5"))
                .andExpect(jsonPath("$.hasMore").value(false));
        mvc.perform(get("/api/calendar").session(me).param("month", "2030-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schedules.length()").value(5))
                .andExpect(jsonPath("$.hasMore").value(false));
        mvc.perform(get("/api/calendar").session(me).param("month", "2030-12").param("page", "-1"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/calendar").session(me).param("month", "2030-12").param("size", "0"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/calendar").session(me).param("month", "2030-12").param("size", "501"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/calendar").session(me).param("month", "2030-12").param("page", "0")
                        .param("cursor", "x"))
                .andExpect(status().isBadRequest());
    }

}
