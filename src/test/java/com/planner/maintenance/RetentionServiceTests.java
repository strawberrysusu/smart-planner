package com.planner.maintenance;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.planner.account.AccountDeletionRepository;
import com.planner.account.AccountDeletionService;
import com.planner.activity.ActivityAction;
import com.planner.activity.ActivityCategory;
import com.planner.activity.ActivityLog;
import com.planner.activity.ActivityRepository;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.notification.Notification;
import com.planner.notification.NotificationRepository;
import com.planner.support.TestAccounts;
import com.planner.user.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class RetentionServiceTests {

    @Autowired MockMvc mvc;
    @Autowired RetentionService retention;
    @Autowired AccountDeletionService accountDeletion;
    @Autowired AccountDeletionRepository deletions;
    @Autowired UserRepository users;
    @Autowired ScheduleRepository schedules;
    @Autowired NotificationRepository notifications;
    @Autowired ActivityRepository activities;
    @Autowired JdbcTemplate db;
    @Autowired Clock clock;

    private long userId(MockHttpSession session) throws Exception {
        return ((Number) session.getAttribute("userId")).longValue();
    }

    @Test
    void runPurgesExpiredAccountAndKeepsTombstoneOnly() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "retention-account@example.com", "정리계정",
                "STUDENT", "SOLO");
        long id = userId(session);
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-04\",\"startTime\":\"09:00\",\"title\":\"정리 일정\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/tasks/lists").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"ret-list\",\"title\":\"정리 목록\",\"color\":\"primary\"}"))
                .andExpect(status().isCreated());
        accountDeletion.requestDeletion(id);
        LocalDateTime now = LocalDateTime.now(clock);
        db.update("update account_deletions set scheduled_for = ? where user_id = ?", now.minusMinutes(1), id);
        db.update("update users set deletion_scheduled_for = ? where id = ?", now.minusMinutes(1), id);

        RetentionService.Report report = retention.run();

        assertThat(report.accounts()).isGreaterThanOrEqualTo(1);
        assertThat(users.findById(id)).isEmpty();
        assertThat(deletions.findByUserId(id)).isPresent().get().satisfies(row -> {
            assertThat(row.isCompleted()).isTrue();
            assertThat(row.getCompletedAt()).isNotNull();
        });
        assertThat(db.queryForObject("select count(*) from schedules where user_id = ?", Integer.class, id)).isZero();
        assertThat(db.queryForObject("select count(*) from tasks where user_id = ?", Integer.class, id))
                .isZero();
        assertThat(db.queryForObject("select count(*) from task_lists where user_id = ?", Integer.class, id))
                .isZero();
        assertThat(db.queryForObject("select count(*) from activity_logs where user_id = ?", Integer.class, id))
                .isZero();
    }

    @Test
    void runPurgesObsoleteNotificationsExpiredActivityOldTrashAndExpiredDevices() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "retention-data@example.com", "정리자료",
                "STUDENT", "SOLO");
        long id = userId(session);
        LocalDateTime now = LocalDateTime.now(clock);

        long oldRead = notifications.save(new Notification(id, null, "오래 전에 읽음", now.minusDays(200))).getId();
        notifications.markRead(id, List.of(oldRead), now.minusDays(150));
        long recentRead = notifications.save(new Notification(id, null, "최근 읽음", now.minusDays(10))).getId();
        notifications.markRead(id, List.of(recentRead), now.minusDays(5));
        notifications.save(new Notification(id, null, "오래된 안읽음", now.minusDays(200)));
        long recentUnread = notifications.save(new Notification(id, null, "최근 안읽음", now.minusDays(10))).getId();
        long orphan = notifications.save(new Notification(id, null, 999999999L, "사라진 할 일 알림",
                now.minusMinutes(5))).getId();

        ActivityLog oldActivity = activities.save(new ActivityLog(id, ActivityCategory.TASK, ActivityAction.CREATED,
                "old", "오래된 활동", now.minusDays(400)));
        ActivityLog recentActivity = activities.save(new ActivityLog(id, ActivityCategory.TASK,
                ActivityAction.CREATED, "recent", "최근 활동", now.minusDays(10)));

        Schedule oldTrash = new Schedule(id, LocalDate.of(2030, 12, 20), LocalTime.NOON, null, "오래된 휴지통",
                null, false);
        oldTrash.moveToTrash(now.minusDays(40));
        long oldTrashId = schedules.saveAndFlush(oldTrash).getId();
        Schedule recentTrash = new Schedule(id, LocalDate.of(2030, 12, 21), LocalTime.NOON, null, "최근 휴지통",
                null, false);
        recentTrash.moveToTrash(now.minusDays(5));
        long recentTrashId = schedules.saveAndFlush(recentTrash).getId();

        String expiredToken = "e".repeat(64);
        db.update("insert into persistent_logins (token_hash, user_id, session_version, expires_at) values (?, ?, ?, ?)",
                expiredToken, id, 0, Timestamp.from(Instant.now(clock).minusSeconds(60)));

        RetentionService.Report report = retention.run();

        assertThat(report.notifications()).isGreaterThanOrEqualTo(3);
        assertThat(report.activityLogs()).isGreaterThanOrEqualTo(1);
        assertThat(report.trashSchedules()).isGreaterThanOrEqualTo(1);
        assertThat(report.expiredDevices()).isGreaterThanOrEqualTo(1);
        assertThat(notifications.findById(oldRead)).isEmpty();
        assertThat(notifications.findById(recentRead)).isPresent();
        assertThat(notifications.findById(recentUnread)).isPresent();
        assertThat(notifications.findById(orphan)).isEmpty();
        assertThat(notifications.findById(recentUnread).orElseThrow().getMessage()).isEqualTo("최근 안읽음");
        assertThat(activities.findById(oldActivity.getId())).isEmpty();
        assertThat(activities.findById(recentActivity.getId())).isPresent();
        assertThat(db.queryForObject("select count(*) from schedules where id = ?", Integer.class, oldTrashId))
                .isZero();
        assertThat(db.queryForObject("select count(*) from schedules where id = ?", Integer.class, recentTrashId))
                .isOne();
        assertThat(db.queryForObject("select count(*) from persistent_logins where token_hash = ?",
                Integer.class, expiredToken)).isZero();
    }

}
