package com.planner.calendar.ical;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import com.planner.auth.LoginSession;
import com.planner.calendar.ScheduleRepository;
import com.planner.support.TestAccounts;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"planner.reminders.enabled=false", "spring.mail.host="})
@AutoConfigureMockMvc
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.ANY)
class IcalApiTests {
    static final String PATH = "/api/calendar/ical";
    @Autowired MockMvc mvc;
    @Autowired JsonMapper mapper;
    @Autowired ScheduleRepository schedules;

    MockHttpSession account(String key) throws Exception { return TestAccounts.surveyed(mvc,"ical-" + key + "@example.com","여행","STUDENT","SOLO"); }
    long owner(MockHttpSession s) { return (Long)s.getAttribute(LoginSession.USER_ID); }
    IcalExchange.Row row(String uid) { return new IcalExchange.Row(uid,"개인 일정","2026-12-01","2026-12-02","00:00","23:59",null); }
    ResultActions load(MockHttpSession s, IcalExchange.Row... rows) throws Exception {
        return postRows(s, rows);
    }
    ResultActions postRows(MockHttpSession s, Object rows) throws Exception {
        return mvc.perform(post(PATH).session(s).header(TestAccounts.HEADER,"fetch").contentType("application/json").content(mapper.writeValueAsBytes(rows)));
    }

    private Map<String, Object> googleEvent() {
        return new HashMap<>(Map.of("uid", "event@example.org", "title", "면접 연습", "date", "2098-04-03",
                "endDate", "2098-04-03", "startTime", "10:00", "endTime", "11:00", "allDay", false));
    }

    @Test void googleDetailsStayPrivateAndAreNeverExportedOrOverwrittenOnRetry() throws Exception {
        var user = account("details");
        var row = googleEvent();
        row.putAll(Map.of("memo", "준비 자료", "address", "강의실", "meetingUrl", "https://meet.example.org/a",
                "eventColor", "teal", "remindMinutes", 30, "memoShared", true, "privateToMe", false));
        postRows(user, List.of(row)).andExpect(status().isOk()).andExpect(jsonPath("$.created").value(1));
        row.put("memo", "수정한 설명");
        row.put("remindMinutes", 5);
        postRows(user, List.of(row)).andExpect(status().isOk()).andExpect(jsonPath("$.skipped").value(1));
        mvc.perform(get("/api/calendar").session(user).param("month", "2098-04"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.schedules.length()").value(1))
                .andExpect(jsonPath("$.schedules[0].privateToMe").value(true))
                .andExpect(jsonPath("$.schedules[0].memoShared").value(false))
                .andExpect(jsonPath("$.schedules[0].memo").value("준비 자료"))
                .andExpect(jsonPath("$.schedules[0].address").value("강의실"))
                .andExpect(jsonPath("$.schedules[0].meetingUrl").value("https://meet.example.org/a"))
                .andExpect(jsonPath("$.schedules[0].eventColor").value("teal"))
                .andExpect(jsonPath("$.schedules[0].remindMinutes").value(30));
        String body = mvc.perform(get(PATH).session(user)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("면접 연습"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).doesNotContain("memo", "address", "meetingUrl", "eventColor", "remindMinutes",
                "준비 자료", "강의실", "meet.example.org", "teal");
    }

    @Test void expiredReminderDoesNotBlockAnImportOrScheduleAnOldNotification() throws Exception {
        var user = account("old-reminder");
        var past = googleEvent();
        past.putAll(Map.of("uid", "old", "date", "2001-04-03", "endDate", "2001-04-03", "remindMinutes", 10));
        postRows(user, List.of(past, googleEvent())).andExpect(status().isOk()).andExpect(jsonPath("$.created").value(2));
        mvc.perform(get("/api/calendar").session(user).param("month", "2001-04"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.schedules.length()").value(1))
                .andExpect(jsonPath("$.schedules[0].remindMinutes").isEmpty());
    }

    @Test void invalidDetailsRollBackTheWholeBatch() throws Exception {
        var user = account("bad-details");
        var rejected = Map.of("meetingUrl", "http://meet.example.org", "eventColor", "bad-color",
                "remindMinutes", 17, "memo", "a".repeat(2001), "address", "a".repeat(301));
        for (var entry : rejected.entrySet()) {
            var invalid = googleEvent();
            invalid.put(entry.getKey(), entry.getValue());
            postRows(user, List.of(row("valid"), invalid)).andExpect(status().isBadRequest());
        }
        assertThat(schedules.countByUserId(owner(user))).isZero();
    }

    @Test void privacyAndStableIdentityAcrossRetriesAndReExport() throws Exception {
        var a=account("a"); var b=account("b");
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(post(PATH).session(a).contentType("application/json").content("[]")).andExpect(status().isForbidden());
        load(a,row("external"),row("external")).andExpect(status().isOk()).andExpect(jsonPath("$.created").value(1)).andExpect(jsonPath("$.skipped").value(1));
        var s=schedules.findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(owner(a),java.time.LocalDate.of(2026,12,1),java.time.LocalDate.of(2026,12,2)).get(0);
        assertThat(s.isPrivateToMe()).isTrue();
        mvc.perform(get(PATH).session(b)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(PATH).session(b).param("scheduleId",s.getId().toString())).andExpect(status().isNotFound());
        String changed="""
            {"title":"수정한 제목","revision":0,"date":"2026-12-01","endDate":"2026-12-02","startTime":"00:00","endTime":"23:59","privateToMe":true,"memo":"secret123"}
            """;
        mvc.perform(put("/api/schedules/range/"+s.getId()).session(a).header(TestAccounts.HEADER,"fetch").contentType("application/json").content(changed)).andExpect(status().isOk());
        load(a,row("external")).andExpect(jsonPath("$.created").value(0));
        var stored=schedules.findByIdAndUserId(s.getId(),owner(a)).orElseThrow();
        assertThat(stored.getMemo()).isEqualTo("secret123");
        assertThat(stored.getRevision()).isEqualTo(1);
        String body=mvc.perform(get(PATH).session(a)).andExpect(jsonPath("$[0].title").value("수정한 제목")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).doesNotContain("secret123","memo","privateToMe","requestId");
        load(a,mapper.readValue(body,IcalExchange.Row[].class)).andExpect(jsonPath("$.skipped").value(1));
        load(b,row("external")).andExpect(jsonPath("$.created").value(1));
    }

    @Test void timedMidnightRangeSurvivesImportAndExport() throws Exception {
        var user = account("timed");
        load(user, new IcalExchange.Row("timed", "시간 지정", "2026-12-01", "2026-12-01",
                "00:00", "23:59", false)).andExpect(status().isOk());
        mvc.perform(get(PATH).session(user)).andExpect(jsonPath("$[0].allDay").value(false));
    }

    @Test void nativeExportUidIsNotImportedAsANewSchedule() throws Exception {
        var a=account("native");
        mvc.perform(post("/api/schedules/range").session(a).header(TestAccounts.HEADER,"fetch").contentType("application/json").content("""
            {"title":"직접 만든 일정","date":"2026-12-01","endDate":"2026-12-01","startTime":"10:00","privateToMe":true}
            """)).andExpect(status().isCreated());
        var body=mvc.perform(get(PATH).session(a)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        load(a, mapper.readValue(body,IcalExchange.Row[].class)).andExpect(jsonPath("$.skipped").value(1));
    }

    @Test void invalidBatchRollsBackAndLimitsAreEnforcedBeforeWriting() throws Exception {
        var a=account("limits");
        load(a,row("valid"), new IcalExchange.Row("bad","잘못된 기간","2026-12-03","2026-12-02","10:00","11:00",null)).andExpect(status().isBadRequest());
        var many=new IcalExchange.Row[101]; Arrays.fill(many,row("many")); load(a,many).andExpect(status().isBadRequest());
        mvc.perform(post(PATH).session(a).header(TestAccounts.HEADER,"fetch").contentType("application/json").content(new byte[256*1024+1])).andExpect(status().is(413));
        load(a).andExpect(status().isBadRequest()); load(a).andExpect(status().isBadRequest());
        load(a,row("rate")).andExpect(status().isTooManyRequests());
        assertThat(schedules.countByUserId(owner(a))).isZero();
    }

    @Test void trashedEventDoesNotFailTheWholeImport() throws Exception {
        var a=account("trash");
        load(a,row("gone")).andExpect(status().isOk());
        var s=schedules.findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(owner(a),java.time.LocalDate.of(2026,12,1),java.time.LocalDate.of(2026,12,2)).get(0);
        mvc.perform(delete("/api/schedules/"+s.getId()).session(a).header(TestAccounts.HEADER,"fetch").param("revision","0"))
                .andExpect(status().is2xxSuccessful());
        load(a,row("gone"),row("fresh")).andExpect(status().isOk()).andExpect(jsonPath("$.created").value(1))
                .andExpect(jsonPath("$.skipped").value(1)).andExpect(jsonPath("$.trashed").value(1));
        assertThat(schedules.countByUserId(owner(a))).isEqualTo(1);
    }
}
