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

    // 알림 줄을 DB에 바로 넣는다 (알림 작업을 거치지 않고 목록만 확인하려고)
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
                // 새것부터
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

        // 화면이 first 만 보여 줬다면 그것만 읽음이 된다. 남의 알림 번호를 섞어 보내도 남의 것은 바뀌지 않는다
        read(me, "{\"ids\":[" + first + "," + othersId + "]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1))
                // 안 읽은 것이 먼저 나온다
                .andExpect(jsonPath("$.items[0].message").value("화면이 목록을 받은 뒤에 온 알림"))
                .andExpect(jsonPath("$.items[0].read").value(false))
                .andExpect(jsonPath("$.items[1].read").value(true));
        mvc.perform(get("/api/notifications").session(other))
                .andExpect(jsonPath("$.unreadCount").value(1));

        // 번호 없이, 빈 목록, 이상한 값은 400
        mvc.perform(post("/api/notifications/read").session(me).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        read(me, "{\"ids\":[]}").andExpect(status().isBadRequest());
        read(me, "{\"ids\":[null]}").andExpect(status().isBadRequest());
        read(me, "{\"ids\":\"모두\"}").andExpect(status().isBadRequest());
    }

    // Codex 19번: 안 읽은 알림이 30개를 넘을 때 목록(최근 30개)을 열면, 목록에 없어서 보지 못한 알림까지 읽음이 됐다.
    // 이제는 보여 준 것만 읽음이 되고, 남은 안 읽은 알림은 다음에 목록을 열 때 맨 위에 나온다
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
                // 다음에 열면 못 본 5개가 맨 위에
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
