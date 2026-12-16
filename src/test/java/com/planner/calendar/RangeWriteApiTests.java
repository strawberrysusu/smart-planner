package com.planner.calendar;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.auth.LoginSession;
import com.planner.notification.Notification;
import com.planner.notification.NotificationRepository;
import com.planner.notification.ReminderService;
import com.planner.support.TestAccounts;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = {"planner.reminders.enabled=false", "spring.mail.host="})
@AutoConfigureMockMvc
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class RangeWriteApiTests {
    private static final String OLD = "/api/schedules";
    private static final String RANGE = OLD + "/range";
    private static final String FIRST = "2026-12-11";
    private static final String LAST = "2026-12-13";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedStart {
        @Bean @Primary Clock rangeClock() {
            return Clock.fixed(Instant.parse("2026-12-09T15:00:00Z"), ZoneId.of("Asia/Seoul"));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ScheduleRepository schedules;
    @Autowired ReminderService reminders;
    @Autowired NotificationRepository notifications;

    private MockHttpSession account(String key) throws Exception {
        return TestAccounts.surveyed(mvc, "range-write-" + key + "@example.com", "여행", "STUDENT", "SOLO");
    }

    private long owner(MockHttpSession session) {
        return (Long) session.getAttribute(LoginSession.USER_ID);
    }

    private static Map<String, Object> range(String day, String last, String start, String end) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("date", day);
        body.put("endDate", last);
        body.put("startTime", start);
        body.put("endTime", end);
        body.put("title", "여행");
        body.put("privateToMe", false);
        return body;
    }

    private static Map<String, Object> trip() {
        return range(FIRST, LAST, "00:00", "23:59");
    }

    private ResultActions save(MockHttpServletRequestBuilder method, MockHttpSession session, Map<String, Object> body)
            throws Exception {
        return mvc.perform(method.session(session).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body)));
    }

    private long create(MockHttpSession session, Map<String, Object> body) throws Exception {
        String result = save(post(RANGE), session, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.revision").value(0)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(result, "$.id")).longValue();
    }

    private ResultActions remove(MockHttpSession session, long id, int revision) throws Exception {
        return mvc.perform(delete(OLD + "/" + id).session(session).header(HEADER, "fetch")
                .param("revision", String.valueOf(revision)));
    }

    private Schedule row(long id) {
        return schedules.findById(id).orElseThrow();
    }

    @Test
    void threeAllDayDatesAreOneRecordThatCanBeExtendedShortenedAndDeleted() throws Exception {
        MockHttpSession session = account("trip");
        var body = trip();
        long id = create(session, body);
        assertThat(row(id).getScheduleDate()).isEqualTo(LocalDate.parse(FIRST));
        assertThat(row(id).getEndDate()).isEqualTo(LocalDate.parse(LAST));
        assertThat(schedules.countByUserId(owner(session))).isOne();

        body.put("revision", 0);
        body.put("endDate", "2026-12-15");
        save(put(RANGE + "/" + id), session, body).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.date").value(FIRST))
                .andExpect(jsonPath("$.endDate").value("2026-12-15")).andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.startTime").value("00:00")).andExpect(jsonPath("$.endTime").value("23:59"));
        body.put("revision", 1);
        body.put("endDate", FIRST);
        save(put(RANGE + "/" + id), session, body).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.endDate").value(FIRST))
                .andExpect(jsonPath("$.revision").value(2));
        assertThat(row(id).getEndDate()).isEqualTo(LocalDate.parse(FIRST));
        assertThat(schedules.countByUserId(owner(session))).isOne();
        remove(session, id, 2).andExpect(status().isNoContent());
        assertThat(schedules.countByUserId(owner(session))).isZero();
    }

    @Test
    void requestIdAcrossPathsReplaysCurrentRecordWithoutRevertingOrDuplicating() throws Exception {
        MockHttpSession session = account("replay");
        var original = range(FIRST, LAST, "22:00", "07:00");
        original.put("requestId", "trip-101");
        long id = create(session, original);
        var changed = new LinkedHashMap<>(original);
        changed.put("revision", 0);
        changed.put("title", "변경");
        changed.put("endDate", "2026-12-14");
        changed.put("endTime", "22:00");
        save(put(OLD + "/" + id), session, changed).andExpect(status().isOk());
        save(post(OLD), session, original).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.title").value("변경"))
                .andExpect(jsonPath("$.endDate").value("2026-12-14")).andExpect(jsonPath("$.endTime").value("22:00"))
                .andExpect(jsonPath("$.revision").value(1));
        assertThat(schedules.countByUserId(owner(session))).isOne();
        assertThat(create(account("replay-other"), original)).isNotEqualTo(id);
    }

    @Test
    void bothDatesCountTowards366DayLimitAndInvalidWritesAreAtomic() throws Exception {
        MockHttpSession session = account("limit");
        var leapYear = range("2028-01-01", "2028-12-31", "22:00", "00:00");
        long id = create(session, leapYear);
        for (var invalid : java.util.List.of(
                range("2028-01-01", "2029-01-01", "22:00", "00:00"),
                range(FIRST, "2026-12-10", "09:00", "10:00"),
                range(FIRST, "2027-02-29", "09:00", "10:00"),
                range("1899-12-31", "1900-01-01", "09:00", "10:00"),
                range("2999-12-31", "3000-01-01", "09:00", "10:00"),
                range(FIRST, FIRST, "22:00", "07:00"), range(FIRST, FIRST, "09:00", "09:00"),
                range(FIRST, LAST, "09:00", null))) {
            save(post(RANGE), session, invalid).andExpect(status().isBadRequest());
            invalid.put("revision", 0);
            save(put(RANGE + "/" + id), session, invalid).andExpect(status().isBadRequest());
        }
        Schedule kept = row(id);
        assertThat(kept.getRevision()).isZero();
        assertThat(kept.getScheduleDate()).isEqualTo(LocalDate.of(2028, 1, 1));
        assertThat(kept.getEndDate()).isEqualTo(LocalDate.of(2028, 12, 31));
        assertThat(schedules.countByUserId(owner(session))).isOne();
    }

    @Test
    void oldPayloadKeepsNullForDaytimeAndOvernight() throws Exception {
        MockHttpSession session = account("legacy");
        for (String end : new String[]{null, "07:00"}) {
            var old = range(FIRST, null, "22:00", end);
            old.remove("endDate");
            String result = save(post(OLD), session, old).andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            Map<String, Object> values = JsonPath.read(result, "$");
            assertThat(values).containsEntry("endDate", null).containsEntry("endTime", end);
            long id = ((Number) values.get("id")).longValue();
            old.put("revision", 0);
            old.put("title", "구형 화면 수정");
            save(put(OLD + "/" + id), session, old).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
            assertThat(row(id).getEndDate()).isNull();
            assertThat(DateTexts.formatTime(row(id).getEndTime())).isEqualTo(end);
        }
    }

    @Test
    void oldPutPreservesDurationWhenEndDateIsMissingOrNull() throws Exception {
        MockHttpSession session = account("move");
        var old = trip();
        long id = create(session, old);
        old.remove("endDate");
        old.put("title", "제목 변경");
        old.put("revision", 0);
        save(put(OLD + "/" + id), session, old).andExpect(status().isOk()).andExpect(jsonPath("$.endDate").value(LAST));
        old.put("endDate", null);
        old.put("date", "2026-12-12");
        old.put("revision", 1);
        save(put(OLD + "/" + id), session, old).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.endDate").value("2026-12-14"));
        old.put("date", "2999-12-31");
        old.put("revision", 2);
        save(put(OLD + "/" + id), session, old).andExpect(status().isBadRequest());
        assertThat(row(id).getEndDate()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(row(id).getRevision()).isEqualTo(2);
    }

    @Test
    void bothRangeAliasesRequireSessionAndCsrfAndOnlyCurrentOwnerCanWrite() throws Exception {
        MockHttpSession session = account("guards");
        MockHttpSession outsider = account("outsider");
        var body = trip();
        long id = create(session, body);
        body.put("endDate", "2026-12-14");
        body.put("revision", 0);
        for (var route : java.util.List.of(post(RANGE), put(RANGE + "/" + id))) {
            String json = JSON.writeValueAsString(body);
            mvc.perform(route.contentType(MediaType.APPLICATION_JSON).content(json).header(HEADER, "fetch"))
                    .andExpect(status().isUnauthorized());
        }
        for (var route : java.util.List.of(post(RANGE), put(RANGE + "/" + id))) {
            mvc.perform(route.session(session).contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body)))
                    .andExpect(status().isForbidden());
        }
        save(put(RANGE + "/" + id), outsider, body).andExpect(status().isNotFound());
        remove(outsider, id, 0).andExpect(status().isNotFound());
        assertThat(row(id).getEndDate()).isEqualTo(LocalDate.parse(LAST));
        assertThat(schedules.countByUserId(owner(session))).isOne();
        save(put(RANGE + "/" + id), session, body).andExpect(status().isOk());
        body.put("endDate", FIRST);
        save(put(RANGE + "/" + id), session, body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEDULE_CHANGED"));
        remove(session, id, 0).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SCHEDULE_CHANGED"));
        assertThat(row(id).getRevision()).isOne();
        assertThat(row(id).getEndDate()).isEqualTo(LocalDate.of(2026, 12, 14));
    }

    @Test
    void reminderFiresOnlyAtFirstStartAndIsRearmedOnlyByMovingStart() throws Exception {
        MockHttpSession session = account("remind");
        var body = range(FIRST, LAST, "00:05", "10:00");
        body.put("remindMinutes", 10);
        long id = create(session, body);
        LocalDateTime due = LocalDateTime.parse("2026-12-10T23:55");
        assertThat(row(id).getRemindAt()).isEqualTo(due);
        reminders.sendDueReminders(due.minusMinutes(1));
        assertThat(notifications.findTop30ByUserIdOrderByIdDesc(owner(session))).isEmpty();
        reminders.sendDueReminders(due);
        assertThat(row(id).getRemindedAt()).isEqualTo(due);
        body.put("endDate", "2026-12-14");
        body.put("revision", 0);
        save(put(RANGE + "/" + id), session, body).andExpect(status().isOk());
        assertThat(row(id).getRemindedAt()).isEqualTo(due);
        reminders.sendDueReminders(due);
        reminders.sendDueReminders(due.plusDays(1));
        assertThat(notifications.findTop30ByUserIdOrderByIdDesc(owner(session)))
                .extracting(Notification::getScheduleId, Notification::getCreatedAt).containsExactly(tuple(id, due));
        body.put("date", LAST);
        body.put("revision", 1);
        save(put(RANGE + "/" + id), session, body).andExpect(status().isOk());
        assertThat(row(id).getRemindedAt()).isNull();
        assertThat(row(id).getRemindAt()).isEqualTo(due.plusDays(2));
        reminders.sendDueReminders(due.plusDays(2));
        assertThat(notifications.findTop30ByUserIdOrderByIdDesc(owner(session)))
                .extracting(Notification::getScheduleId, Notification::getCreatedAt)
                .containsExactly(tuple(id, due.plusDays(2)), tuple(id, due));
    }

    @Test
    void overdueStartIsNotDeliveredInTheMiddleOfAnOngoingRange() throws Exception {
        MockHttpSession session = account("late");
        var body = range(FIRST, LAST, "09:00", "17:00");
        body.put("remindMinutes", 30);
        long id = create(session, body);
        LocalDateTime midRange = LocalDateTime.parse("2026-12-12T08:30");
        reminders.sendDueReminders(midRange);
        assertThat(row(id).getRemindedAt()).isEqualTo(midRange);
        assertThat(notifications.findTop30ByUserIdOrderByIdDesc(owner(session))).isEmpty();
    }

    @Test
    void guardedCreatePreservesFirstColorAndAllowsRetryCopyAndRecreation() throws Exception {
        var user = account("duplicate");
        var body = range(FIRST, FIRST, "10:00", "11:00");
        body.put("preventDuplicate", true);
        body.put("eventColor", "yellow");
        body.put("requestId", "first");
        long id = create(user, body);
        save(post(RANGE), user, body).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        body.put("requestId", "reopened");
        body.put("eventColor", "gray");
        body.put("title", "  여행  ");
        save(post(RANGE), user, body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_SCHEDULE"));
        assertThat(schedules.countByUserId(owner(user))).isOne();
        assertThat(row(id).getEventColor()).isEqualTo("yellow");
        assertThat(create(account("different-owner"), body)).isNotEqualTo(id);
        remove(user, id, 0).andExpect(status().is2xxSuccessful());
        assertThat(create(user, body)).isNotEqualTo(id);
        body.put("requestId", "copy");
        body.put("preventDuplicate", false);
        create(user, body);
        assertThat(schedules.countByUserId(owner(user))).isEqualTo(2);
    }

    @Test
    void guardDistinguishesPeriodsAndKeepsValidOverlaps() throws Exception {
        var user = account("guard-range");
        var body = trip();
        body.put("preventDuplicate", true);
        create(user, body);
        save(post(RANGE), user, body).andExpect(status().isConflict());
        body.put("title", "두 번째 일정");
        create(user, body);
        body.put("endDate", FIRST);
        create(user, body);
        body.put("startTime", "01:00");
        create(user, body);
        body.put("endTime", null);
        create(user, body);
        save(post(RANGE), user, body).andExpect(status().isConflict());
        assertThat(schedules.countByUserId(owner(user))).isEqualTo(5);
    }

    @Test
    void guardMatchesLegacyOvernightWithExplicitEndDate() throws Exception {
        var user = account("guard-night");
        var body = range(FIRST, null, "22:00", "07:00");
        create(user, body);
        body.put("preventDuplicate", true);
        body.put("endDate", "2026-12-12");
        save(post(RANGE), user, body).andExpect(status().isConflict());
        body.put("endDate", LAST);
        create(user, body);
    }
}
