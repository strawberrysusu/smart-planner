package com.planner.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static com.planner.support.TestAccounts.HEADER;

import com.planner.auth.LoginSession;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.support.TestAccounts;
import com.planner.support.Together;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest @AutoConfigureMockMvc @AutoConfigureTestDatabase
class MultiReminderTests {
    @Autowired MockMvc mvc;
    @Autowired ReminderService dispatcher;
    @Autowired ScheduleRepository schedules;
    @Autowired JdbcTemplate db;
    @Autowired Clock clock;
    @Autowired com.planner.calendar.trash.TrashService trash;
    @Autowired org.springframework.beans.factory.config.AutowireCapableBeanFactory factory;
    MockHttpSession owner;
    Long id;
    final LocalDateTime start = LocalDateTime.of(2042, 1, 2, 9, 0);

    String endpoint() { return "/api/schedules/" + id + "/extra-reminders"; }

    void fixture(String name, Integer legacy) throws Exception {
        owner = TestAccounts.surveyed(mvc, "multi-" + name + "@example.com", "알림", "STUDENT", "SOLO");
        id = schedules.save(new Schedule((Long)owner.getAttribute(LoginSession.USER_ID), start.toLocalDate(),
                start.toLocalTime(), null, "회의", legacy, false)).getId();
    }

    @AfterEach void clean() { if (id != null) db.update("delete from schedules where id=?", id); }

    void add(int lead) throws Exception {
        mvc.perform(put(endpoint() + "/" + lead).session(owner).header(HEADER, "fetch")).andExpect(status().isOk());
    }

    int count() { return db.queryForObject("select count(*) from notifications where schedule_id=?", Integer.class, id); }

    void edit(LocalDateTime time, String title, Integer legacy) {
        var s = schedules.findById(id).orElseThrow();
        s.update(time.toLocalDate(), null, time.toLocalTime(), null, title, legacy, false);
        schedules.save(s);
    }

    @Test void midnightExtraRunsOnce() throws Exception {
        fixture("midnight", null);
        add(Schedule.MIDNIGHT);
        var midnight = start.toLocalDate().atStartOfDay();
        dispatcher.sendDueReminders(midnight.minusMinutes(1));
        assertThat(count()).isZero();
        dispatcher.sendDueReminders(midnight);
        dispatcher.sendDueReminders(midnight.plusMinutes(1));
        assertThat(count()).isOne();
    }

    @Test void expiredChoicesAndRemovedReminderStayOutOfTheBell() throws Exception {
        fixture("choices", null);
        add(60);
        var soon = LocalDateTime.now(clock).plusMinutes(20).withSecond(0).withNano(0);
        edit(soon, "회의", null);
        mvc.perform(get(endpoint()).session(owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.expiredMinutes").value(org.hamcrest.Matchers.hasItems(30, 60, 1440)))
                .andExpect(jsonPath("$.extraMinutes[0]").value(60));
        mvc.perform(delete(endpoint() + "/60").session(owner).header(HEADER, "fetch"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.extraMinutes.length()").value(0));
        add(5);
        dispatcher.sendDueReminders(soon.minusMinutes(6));
        assertThat(count()).isZero();
        dispatcher.sendDueReminders(soon.minusMinutes(5));
        dispatcher.sendDueReminders(soon.minusMinutes(4));
        assertThat(count()).isEqualTo(1);
    }

    @Test void primaryAndExtrasReachExistingBellOnceEvenAcrossConcurrentRuns() throws Exception {
        fixture("bell", 10);
        add(10); add(1440); add(1440);
        mvc.perform(get(endpoint()).session(owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.primaryMinutes").value(10)).andExpect(jsonPath("$.extraMinutes.length()").value(1))
                .andExpect(jsonPath("$.extraMinutes[0]").value(1440));
        dispatcher.sendDueReminders(start.minusDays(1).minusSeconds(1)); assertThat(count()).isZero();
        var due = start.minusDays(1);
        assertThat(Together.run(List.of(() -> dispatcher.sendDueReminders(due), () -> dispatcher.sendDueReminders(due))))
                .allMatch(result -> result instanceof Integer);
        assertThat(count()).isEqualTo(1);
        dispatcher.sendDueReminders(start.minusMinutes(10)); dispatcher.sendDueReminders(start.minusMinutes(9));
        mvc.perform(get("/api/notifications").session(owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2)).andExpect(jsonPath("$.items[1].message").value("일정 알림 · 1월 2일 09:00 회의 (하루 전 알림)"))
                .andExpect(jsonPath("$.items[0].message").value("일정 알림 · 1월 2일 09:00 회의"));
    }

    @Test void freshDispatcherUsesDatabaseReceiptsAndCatchesUpOnlyBeforeStart() throws Exception {
        fixture("restart", null); add(1440); add(10);
        var due = start.minusMinutes(3);
        dispatcher.sendDueReminders(due);
        assertThat(count()).isEqualTo(2);
        assertThat(db.queryForList("select message from notifications where schedule_id=?", String.class, id))
                .containsExactlyInAnyOrder("일정 알림 · 1월 2일 09:00 회의 (하루 전 알림)",
                        "일정 알림 · 1월 2일 09:00 회의 (10분 전 알림)");
        var fresh = factory.createBean(ReminderService.class);
        fresh.sendDueReminders(due.plusMinutes(1)); assertThat(count()).isEqualTo(2);
        edit(start.plusDays(2), "옮긴 일정", null);
        fresh.sendDueReminders(start.plusDays(2)); assertThat(count()).isEqualTo(2);
    }

    @Test void allDayRemindersKeepTheLeadSuffix() throws Exception {
        fixture("allday", null);
        var s = schedules.findById(id).orElseThrow();
        s.update(start.toLocalDate(), start.toLocalDate(), LocalTime.MIDNIGHT, LocalTime.of(23, 59), "휴가", null, false);
        schedules.save(s);
        add(1440); add(60); add(10);
        dispatcher.sendDueReminders(start.toLocalDate().atStartOfDay().minusMinutes(5));
        assertThat(db.queryForList("select message from notifications where schedule_id=?", String.class, id))
                .containsExactlyInAnyOrder("일정 알림 · 1월 2일 종일 휴가 (하루 전 알림)",
                        "일정 알림 · 1월 2일 종일 휴가 (1시간 전 알림)", "일정 알림 · 1월 2일 종일 휴가 (10분 전 알림)");
    }

    @Test void preUpgradeMarkerWithoutNewReceiptIsNotReplayed() throws Exception {
        fixture("upgrade", 10);
        db.update("update schedules set reminded_at=? where id=?", start.minusMinutes(10), id);
        dispatcher.sendDueReminders(start.minusMinutes(9)); assertThat(count()).isZero();
    }

    @Test void titleEditRemovalAndPrimaryHandoffDoNotRepeatButMovedStartRearms() throws Exception {
        fixture("edit", null); add(1440); add(10); add(5);
        mvc.perform(delete(endpoint() + "/5").session(owner).header(HEADER, "fetch")).andExpect(status().isOk());
        var due = start.minusDays(1);
        dispatcher.sendDueReminders(due); assertThat(count()).isEqualTo(1);
        edit(start, "바뀐 제목", 1440); dispatcher.sendDueReminders(due.plusMinutes(1));
        assertThat(count()).isEqualTo(1);
        edit(start, "다시 변경", null); dispatcher.sendDueReminders(due.plusMinutes(2)); assertThat(count()).isEqualTo(1);
        var moved = start.plusDays(3); edit(moved, "다음 회의", null);
        dispatcher.sendDueReminders(start.minusMinutes(10)); assertThat(count()).isEqualTo(1);
        dispatcher.sendDueReminders(moved.minusDays(1)); dispatcher.sendDueReminders(moved.minusMinutes(5));
        dispatcher.sendDueReminders(moved); assertThat(count()).isEqualTo(3);
    }

    @Test void rejectForeignDeletedInvalidOrPastSettingsAndKeepRulesOnRestore() throws Exception {
        fixture("trash", null); add(1440); add(10);
        var other = TestAccounts.surveyed(mvc, "multi-other@example.com", "타인", "STUDENT", "SOLO");
        mvc.perform(get(endpoint())).andExpect(status().isUnauthorized());
        mvc.perform(get(endpoint()).session(other)).andExpect(status().isNotFound());
        mvc.perform(put(endpoint() + "/30").session(other).header(HEADER, "fetch")).andExpect(status().isNotFound());
        mvc.perform(delete(endpoint() + "/10").session(other).header(HEADER, "fetch")).andExpect(status().isNotFound());
        mvc.perform(put(endpoint() + "/13").session(owner).header(HEADER, "fetch")).andExpect(status().isBadRequest());
        LocalDateTime soon = LocalDateTime.now(clock).plusMinutes(20).withSecond(0).withNano(0);
        edit(soon, "복원 회의", null);
        mvc.perform(put(endpoint() + "/30").session(owner).header(HEADER, "fetch")).andExpect(status().isBadRequest());
        var s = schedules.findById(id).orElseThrow(); s.moveToTrash(LocalDateTime.now(clock)); schedules.save(s);
        dispatcher.sendDueReminders(soon.minusMinutes(1)); assertThat(count()).isZero();
        mvc.perform(get(endpoint()).session(owner)).andExpect(status().isNotFound());
        mvc.perform(post("/api/calendar/trash/" + id + "/restore").param("revision", "2").session(owner).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        dispatcher.sendDueReminders(soon.minusMinutes(10)); assertThat(count()).isEqualTo(1);
        assertThat(db.queryForList("select lead_minutes from notifications where schedule_id=?", Integer.class, id)).containsExactly(10);
        var archived = schedules.findById(id).orElseThrow();
        archived.moveToTrash(LocalDateTime.now(clock)); schedules.save(archived);
        assertThat(count()).isOne();
        mvc.perform(get("/api/notifications").session(owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0)).andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(post("/api/calendar/trash/" + id + "/restore").param("revision", "4").session(owner).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        dispatcher.sendDueReminders(soon.minusMinutes(9));
        mvc.perform(get("/api/notifications").session(owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1)).andExpect(jsonPath("$.items.length()").value(1));
        db.update("update schedules set deleted_at=? where id=?", LocalDateTime.now(clock).minusDays(31), id);
        trash.purgeExpired();
        assertThat(db.queryForObject("select count(*) from schedule_extra_reminders where schedule_id=?", Integer.class, id)).isZero();
        assertThat(count()).isZero();
    }
}
