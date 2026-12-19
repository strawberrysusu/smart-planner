package com.planner.calendar.ical;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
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
        return mvc.perform(post(PATH).session(s).header(TestAccounts.HEADER,"fetch").contentType("application/json").content(mapper.writeValueAsBytes(rows)));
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
