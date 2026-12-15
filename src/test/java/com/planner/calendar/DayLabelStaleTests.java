package com.planner.calendar;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class DayLabelStaleTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CalendarService calendarService;

    @Autowired
    private DayLabelRepository dayLabelRepository;

    private List<Number> labelIds(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.labels[*].id");
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions set(MockHttpSession session, String date, long labelId, long previous) throws Exception {
        return mvc.perform(put("/api/day-labels/" + date).session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"labelId\":" + labelId + ",\"previousLabelId\":" + previous + "}"));
    }

    private ResultActions clear(MockHttpSession session, String date, long shown) throws Exception {
        return mvc.perform(delete("/api/day-labels/" + date).param("labelId", String.valueOf(shown))
                .session(session).header(HEADER, "fetch"));
    }

    private Long labelOn(long userId, String date) {
        return dayLabelRepository.findByUserIdAndLabelDate(userId, LocalDate.parse(date)).map(DayLabel::getLabelId)
                .orElse(null);
    }

    @Test
    void anOldCalendarCannotRemoveOrReplaceALabelItNeverSaw() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "dl-stale@example.com", "옛달력", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        List<Number> ids = labelIds(me);
        long a = ids.get(0).longValue();
        long b = ids.get(1).longValue();
        long c = ids.get(2).longValue();

        set(me, "2026-12-10", a, 0).andExpect(status().isOk());
        set(me, "2026-12-10", b, a).andExpect(status().isOk());
        clear(me, "2026-12-10", a)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(CalendarRuleException.DAY_LABEL_CHANGED));
        assertThat(labelOn(userId, "2026-12-10")).isEqualTo(b);
        set(me, "2026-12-10", c, a).andExpect(status().isConflict());
        assertThat(labelOn(userId, "2026-12-10")).isEqualTo(b);

        set(me, "2026-12-11", b, 0).andExpect(status().isOk());
        set(me, "2026-12-11", a, 0).andExpect(status().isConflict());
        assertThat(labelOn(userId, "2026-12-11")).isEqualTo(b);

        clear(me, "2026-12-10", b).andExpect(status().isNoContent());
        assertThat(labelOn(userId, "2026-12-10")).isNull();
        set(me, "2026-12-11", a, b).andExpect(status().isOk());
        assertThat(labelOn(userId, "2026-12-11")).isEqualTo(a);
    }

    @Test
    void alreadyDoneIsFine() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "dl-same@example.com", "같은일", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        long a = labelIds(me).get(0).longValue();
        long b = labelIds(me).get(1).longValue();

        set(me, "2026-12-12", a, 0).andExpect(status().isOk());
        set(me, "2026-12-12", a, 0).andExpect(status().isOk());
        clear(me, "2026-12-12", a).andExpect(status().isNoContent());
        clear(me, "2026-12-12", b).andExpect(status().isNoContent());
        assertThat(labelOn(userId, "2026-12-12")).isNull();
    }

    @Test
    void requestsMustSayWhatTheScreenShowed() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "dl-old@example.com", "예전화면", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        long a = labelIds(me).get(0).longValue();
        set(me, "2026-12-13", a, 0).andExpect(status().isOk());

        mvc.perform(put("/api/day-labels/2026-12-13").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"labelId\":" + a + "}"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/day-labels/2026-12-13").session(me).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/day-labels/2026-12-13").param("labelId", "abc").session(me).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        assertThat(labelOn(userId, "2026-12-13")).isEqualTo(a);
    }

    @Test
    void twoScreensChangingTheSameDateAtOnce() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "dl-race@example.com", "동시", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        List<Number> ids = labelIds(me);
        long a = ids.get(0).longValue();
        long b = ids.get(1).longValue();
        long c = ids.get(2).longValue();

        for (int round = 0; round < 10; round++) {
            LocalDate date = LocalDate.of(2033, 1, 1).plusDays(round);
            calendarService.setDayLabel(userId, date, a, 0L);
            List<Callable<Object>> jobs = new ArrayList<>();
            jobs.add(() -> calendarService.setDayLabel(userId, date, b, a));
            jobs.add(() -> calendarService.setDayLabel(userId, date, c, a));
            List<Object> results = Together.run(jobs);
            long ok = results.stream().filter(r -> r instanceof DayLabel).count();
            long conflict = results.stream()
                    .filter(r -> r instanceof CalendarRuleException e && e.getStatus().value() == 409).count();
            assertThat(ok).as("round %d %s", round, results).isEqualTo(1);
            assertThat(conflict).isEqualTo(1);
            Long now = dayLabelRepository.findByUserIdAndLabelDate(userId, date).map(DayLabel::getLabelId).orElse(null);
            assertThat(now).isIn(b, c);
        }
    }

}
