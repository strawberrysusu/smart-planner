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

// Codex 3차 8번: 옛 달력에서 날짜 라벨을 떼면, 그사이 다른 탭이 바꿔 둔 라벨(지금 붙어 있는 것)이 지워졌다.
// 바꾸기(붙이기)도 같아서, 다른 탭이 붙인 라벨을 모르는 채로 덮어썼다.
// 이제 화면은 그 날짜에 자기가 보던 라벨 번호를 같이 보내고(없으면 0), 서버는 회원 줄을 잠근 뒤 지금 라벨과 다르면 409 로 답한다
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

        // 이 화면은 10일에 a 를 보고 있다. 다른 탭이 10일을 b 로 바꿨다
        set(me, "2026-12-10", a, 0).andExpect(status().isOk());
        set(me, "2026-12-10", b, a).andExpect(status().isOk());
        // 옛 화면에서 "a 떼기" → 409, b 는 그대로
        clear(me, "2026-12-10", a)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(CalendarRuleException.DAY_LABEL_CHANGED));
        assertThat(labelOn(userId, "2026-12-10")).isEqualTo(b);
        // 옛 화면에서 "c 붙이기"(a 를 c 로 바꾸기) → 409, b 는 그대로
        set(me, "2026-12-10", c, a).andExpect(status().isConflict());
        assertThat(labelOn(userId, "2026-12-10")).isEqualTo(b);

        // 이 화면은 11일에 아무것도 없다고 본다. 다른 탭이 11일에 b 를 붙였다. 옛 화면의 "a 붙이기" → 409
        set(me, "2026-12-11", b, 0).andExpect(status().isOk());
        set(me, "2026-12-11", a, 0).andExpect(status().isConflict());
        assertThat(labelOn(userId, "2026-12-11")).isEqualTo(b);

        // 새로 받아 와서 지금 라벨을 보고 하면 된다
        clear(me, "2026-12-10", b).andExpect(status().isNoContent());
        assertThat(labelOn(userId, "2026-12-10")).isNull();
        set(me, "2026-12-11", a, b).andExpect(status().isOk());
        assertThat(labelOn(userId, "2026-12-11")).isEqualTo(a);
    }

    // 이미 원하는 상태면 그대로 성공이다 (다른 탭이 먼저 같은 일을 했을 때)
    @Test
    void alreadyDoneIsFine() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "dl-same@example.com", "같은일", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        long a = labelIds(me).get(0).longValue();
        long b = labelIds(me).get(1).longValue();

        // 다른 탭이 먼저 a 를 붙였다. 이 화면(없음을 봄)도 a 를 붙이면 → 200 (결과가 같다)
        set(me, "2026-12-12", a, 0).andExpect(status().isOk());
        set(me, "2026-12-12", a, 0).andExpect(status().isOk());
        // 다른 탭이 먼저 뗐다. 이 화면(b 를 봄)이 떼면 → 204 (이미 없다)
        clear(me, "2026-12-12", a).andExpect(status().isNoContent());
        clear(me, "2026-12-12", b).andExpect(status().isNoContent());
        assertThat(labelOn(userId, "2026-12-12")).isNull();
    }

    // 화면이 본 것을 보내지 않은 요청(예전 화면)은 400 "새로고침"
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

    // 같은 날짜를 보던 두 화면이 같은 순간에 서로 다른 라벨로 바꾸면 하나만 되고, 다른 하나는 409 (10번)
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
