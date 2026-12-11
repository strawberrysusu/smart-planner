package com.planner.calendar.trash;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static com.planner.support.TestAccounts.HEADER;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.Callable;
import com.planner.support.Together;
import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.Schedule;
import java.time.LocalDateTime;
import com.jayway.jsonpath.JsonPath;
import com.planner.calendar.ScheduleRepository;
import com.planner.notification.Notification;
import com.planner.notification.NotificationRepository;
import com.planner.support.TestAccounts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class TrashApiTests {
    @Autowired MockMvc mvc;
    @Autowired ScheduleRepository schedules;
    @Autowired NotificationRepository notifications;
    @Autowired TrashService trash;
    @Autowired JdbcTemplate db;
    @Autowired Clock clock;
    private static final String CONTENT = """
            {"date":"2035-12-30","endDate":"2036-01-02","startTime":"12:00","endTime":"13:00","title":"private-goal",
             "remindMinutes":30,"privateToMe":true,"memo":"private-note","address":"private-place","eventColor":"teal",
             "meetingUrl":"https://example.org/room","requestId":"stable-key"}
            """;
    MockHttpSession user(String name) throws Exception {
        return TestAccounts.surveyed(mvc, "trash-" + name + "@example.com", "테스트", "STUDENT", "TEAM");
    }
    ResultActions create(MockHttpSession who) throws Exception {
        return mvc.perform(post("/api/schedules/range").session(who).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON).content(CONTENT));
    }
    long id(MockHttpSession who) throws Exception {
        return ((Number) JsonPath.read(create(who).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }
    ResultActions remove(MockHttpSession who, long id, int revision) throws Exception {
        return mvc.perform(delete("/api/schedules/{id}", id).session(who).header(HEADER, "fetch").param("revision", "" + revision));
    }
    ResultActions restore(MockHttpSession who, long id, int revision) throws Exception {
        return mvc.perform(post("/api/calendar/trash/{id}/restore", id).session(who).header(HEADER, "fetch").param("revision", "" + revision));
    }
    @Test void originalDeleteHidesFromAllActiveReadsAndOwnerAloneCanRestoreTheSameRow() throws Exception {
        var owner = user("owner"); var other = user("other"); long id = id(owner);
        String team = mvc.perform(post("/api/teams").session(owner).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"휴지통 검증팀\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/teams/join").session(other).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content("{\"inviteCode\":\"" + JsonPath.read(team, "$.team.inviteCode") + "\"}")).andExpect(status().isOk());
        var row = schedules.findById(id).orElseThrow(); long uid = row.getUserId();
        notifications.save(new Notification(uid, id, "private-alert", LocalDateTime.now(clock)));
        remove(other, id, 0).andExpect(status().isNotFound());
        remove(owner, id, 3).andExpect(status().isConflict());
        remove(owner, id, 0).andExpect(status().isNoContent());
        remove(owner, id, 0).andExpect(status().isNotFound());
        assertThat(schedules.findById(id)).isEmpty(); assertThat(schedules.countByUserId(uid)).isZero();
        assertThat(schedules.markReminded(id, row.getRemindAt(), row.getRemindAt())).isZero();
        for (String month : new String[]{"2035-12", "2036-01"}) mvc.perform(get("/api/calendar").session(owner).param("month", month)).andExpect(jsonPath("$.schedules").isEmpty());
        mvc.perform(get("/api/teams/calendar").session(other).param("month", "2036-01"))
                .andExpect(jsonPath("$.members[0].schedules").isEmpty());
        mvc.perform(get("/api/calendar/search").session(owner).param("q", "private-goal")).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get("/api/calendar/search").session(other).param("scope", "team").param("q", "2036-01"))
                .andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get("/api/notifications").session(owner)).andExpect(jsonPath("$.items").isEmpty()).andExpect(jsonPath("$.unreadCount").value(0));
        mvc.perform(get("/api/calendar/trash").session(other)).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get("/api/calendar/trash").session(owner)).andExpect(jsonPath("$.items[0].id").value(id)).andExpect(jsonPath("$.items[0].revision").value(1));
        restore(other, id, 1).andExpect(status().isNotFound()); restore(owner, id, 0).andExpect(status().isConflict());
        create(owner).andExpect(status().isConflict()); // Retransmitting the original create must not resurrect the row.
        restore(owner, id, 1).andExpect(status().isNoContent()); restore(owner, id, 1).andExpect(status().isNotFound());
        var back = schedules.findById(id).orElseThrow();
        assertThat(back.getRevision()).isEqualTo(2); assertThat(back.getEndDate()).isEqualTo(row.getEndDate());
        assertThat(back.getScheduleDate()).isEqualTo(row.getScheduleDate()); assertThat(back.getRemindAt()).isEqualTo(row.getRemindAt());
        assertThat(back.getMemo()).isEqualTo("private-note"); assertThat(back.getAddress()).isEqualTo("private-place");
        assertThat(back.getMeetingUrl()).isEqualTo("https://example.org/room"); assertThat(back.getEventColor()).isEqualTo("teal");
        assertThat(back.isPrivateToMe()).isTrue(); assertThat(notifications.countByUserIdAndReadAtIsNull(uid)).isOne();
        remove(owner, id, 0).andExpect(status().isConflict());
        remove(owner, id, 2).andExpect(status().isNoContent()); restore(owner, id, 1).andExpect(status().isConflict());
    }
    @Test void simultaneousRestoresCannotExceedTheDailyCap() throws Exception {
        var owner = user("capacity"); long first = id(owner);
        var original = schedules.findById(first).orElseThrow(); long uid = original.getUserId();
        java.util.function.Supplier<Schedule> newRow = () -> new Schedule(uid, original.getScheduleDate(), original.getStartTime(), null, "test", null, false);
        long second = schedules.save(newRow.get()).getId();
        remove(owner, first, 0).andExpect(status().isNoContent()); remove(owner, second, 0).andExpect(status().isNoContent());
        schedules.saveAll(java.util.stream.IntStream.range(0, Schedule.MAX_PER_DAY - 1).mapToObj(n -> newRow.get()).toList());
        var outcomes = Together.run(List.<Callable<Object>>of(() -> { trash.restore(uid, first, 1); return 204; }, () -> { trash.restore(uid, second, 1); return 204; }));
        assertThat(outcomes.stream().filter(x -> x.equals(204)).count()).isOne();
        assertThat(outcomes.stream().filter(x -> x instanceof CalendarRuleException e && e.getStatus().value() == 409).count()).isOne();
        assertThat(trash.list(uid, 0).items()).hasSize(1); assertThat(schedules.countByUserId(uid)).isEqualTo(Schedule.MAX_PER_DAY);
    }
    @Test void deadlineIsEnforcedBeforeCleanupAndPurgeDeletesTheArchivedRowAndItsNotificationOnly() throws Exception {
        var owner = user("expiry"); long id = id(owner); long uid = schedules.findById(id).orElseThrow().getUserId();
        notifications.save(new Notification(uid, id, "purge-me", LocalDateTime.now(clock)));
        remove(owner, id, 0).andExpect(status().isNoContent());
        db.update("update schedules set deleted_at = ? where id = ?", LocalDateTime.now(clock).minusDays(30), id);
        mvc.perform(get("/api/calendar/trash").session(owner)).andExpect(jsonPath("$.items").isEmpty());
        restore(owner, id, 1).andExpect(status().isNotFound()); trash.purgeExpired();
        assertThat(db.queryForObject("select count(*) from schedules where id = ?", Long.class, id)).isZero();
        assertThat(db.queryForObject("select count(*) from notifications where schedule_id = ?", Long.class, id)).isZero();
    }
}
