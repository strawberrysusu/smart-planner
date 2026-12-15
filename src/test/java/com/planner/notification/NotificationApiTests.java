package com.planner.notification;

import static com.planner.support.TestAccounts.HEADER;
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
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class NotificationApiTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private NotificationRepository notificationRepository;

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private long addNotification(long userId, String message) {
        return notificationRepository.save(new Notification(userId, null, message, LocalDateTime.of(2026, 12, 9, 13, 50)))
                .getId();
    }

    @Test
    void seesOnlyMyOwnNotifications() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "noti-me@example.com", "나", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "noti-other@example.com", "남", "STUDENT", "SOLO");
        long myId = userIdOf(me);
        long otherId = userIdOf(other);
        addNotification(myId, "첫 번째");
        addNotification(myId, "두 번째");
        addNotification(otherId, "남의 알림");

        mvc.perform(get("/api/notifications").session(me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].message").value("두 번째"))
                .andExpect(jsonPath("$.items[0].createdAt").value("2026-12-09 13:50"))
                .andExpect(jsonPath("$.items[0].read").value(false));

        mvc.perform(get("/api/notifications").session(other))
                .andExpect(jsonPath("$.unreadCount").value(1))
                .andExpect(jsonPath("$.items[0].message").value("남의 알림"));
    }

    private org.springframework.test.web.servlet.ResultActions read(MockHttpSession session, String body)
            throws Exception {
        return mvc.perform(post("/api/notifications/read").session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void readMarksOnlyTheShownOnesAndOnlyMine() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "noti-read@example.com", "읽기", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "noti-read2@example.com", "남2", "STUDENT", "SOLO");
        long myId = userIdOf(me);
        long first = addNotification(myId, "먼저 온 알림");
        addNotification(myId, "화면이 목록을 받은 뒤에 온 알림");
        long othersId = addNotification(userIdOf(other), "남의 알림");

        read(me, "{\"ids\":[" + first + "," + othersId + "]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1))
                .andExpect(jsonPath("$.items[0].message").value("화면이 목록을 받은 뒤에 온 알림"))
                .andExpect(jsonPath("$.items[0].read").value(false))
                .andExpect(jsonPath("$.items[1].read").value(true));
        mvc.perform(get("/api/notifications").session(other))
                .andExpect(jsonPath("$.unreadCount").value(1));

        mvc.perform(post("/api/notifications/read").session(me).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        read(me, "{\"ids\":[]}").andExpect(status().isBadRequest());
        read(me, "{\"ids\":[null]}").andExpect(status().isBadRequest());
        read(me, "{\"ids\":\"모두\"}").andExpect(status().isBadRequest());
    }

    @Test
    void moreThanThirtyUnreadAreReadOverTwoOpenings() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "noti-many@example.com", "많음", "STUDENT", "SOLO");
        long myId = userIdOf(me);
        for (int i = 1; i <= 35; i++) {
            addNotification(myId, "알림 " + i);
        }

        String first = mvc.perform(get("/api/notifications").session(me))
                .andExpect(jsonPath("$.unreadCount").value(35))
                .andExpect(jsonPath("$.items.length()").value(30))
                .andExpect(jsonPath("$.items[0].message").value("알림 35"))
                .andReturn().getResponse().getContentAsString();
        List<Number> shown = JsonPath.read(first, "$.items[*].id");
        read(me, "{\"ids\":" + shown + "}")
                .andExpect(jsonPath("$.unreadCount").value(5))
                .andExpect(jsonPath("$.items[0].message").value("알림 5"))
                .andExpect(jsonPath("$.items[4].message").value("알림 1"))
                .andExpect(jsonPath("$.items[4].read").value(false))
                .andExpect(jsonPath("$.items[5].read").value(true));

        String second = mvc.perform(get("/api/notifications").session(me)).andReturn().getResponse()
                .getContentAsString();
        List<Number> unreadShown = JsonPath.read(second, "$.items[?(@.read == false)].id");
        read(me, "{\"ids\":" + unreadShown + "}")
                .andExpect(jsonPath("$.unreadCount").value(0));
    }

    @Test
    void needsLoginAndHeader() throws Exception {
        mvc.perform(get("/api/notifications"))
                .andExpect(status().isUnauthorized());

        MockHttpSession me = TestAccounts.surveyed(mvc, "noti-guard@example.com", "문지기", "STUDENT", "SOLO");
        mvc.perform(post("/api/notifications/read").session(me).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[1]}"))
                .andExpect(status().isForbidden());
    }

}
