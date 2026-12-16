package com.planner.label;

import static com.planner.support.TestAccounts.settingsHeaders;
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
import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.CalendarService;
import com.planner.calendar.DayLabelRepository;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class LabelStaleTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private LabelService labelService;

    @Autowired
    private LabelRepository labelRepository;

    @Autowired
    private DayLabelRepository dayLabelRepository;

    @Autowired
    private CalendarService calendarService;

    private ResultActions sendLabel(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            MockHttpSession session, String body) throws Exception {
        return send(request.headers(settingsHeaders(mvc, session)), session, body);
    }

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            MockHttpSession session, String body) throws Exception {
        return mvc.perform(request.session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private List<Number> labelIds(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/settings").session(session).headers(settingsHeaders(mvc, session))).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.labels[*].id");
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions remove(MockHttpSession session, long id, String dayCount) throws Exception {
        var request = delete("/api/labels/" + id).session(session).headers(settingsHeaders(mvc, session)).header(HEADER, "fetch");
        return mvc.perform(dayCount == null ? request : request.param("dayCount", dayCount));
    }

    @Test
    void deletingWithAnOldDayCountAsksAgainWithTheNewNumber() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lb-del-count@example.com", "날짜수", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        long label = labelIds(me).get(3).longValue();

        for (String date : new String[] { "2026-12-20", "2026-12-21", "2026-12-22" }) {
            send(put("/api/day-labels/" + date), me, "{\"labelId\":" + label + ",\"previousLabelId\":0}")
                    .andExpect(status().isOk());
        }
        remove(me, label, "0")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(LabelService.DAY_COUNT_CHANGED))
                .andExpect(jsonPath("$.dayCount").value(3));
        assertThat(labelRepository.findById(label)).isPresent();
        assertThat(dayLabelRepository.findByUserIdAndLabelDateBetween(userId, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 31))).hasSize(3);

        remove(me, label, "3").andExpect(status().isOk());
        assertThat(labelRepository.findById(label)).isEmpty();
        assertThat(dayLabelRepository.findByUserIdAndLabelDateBetween(userId, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 31))).isEmpty();

        long another = labelIds(me).get(0).longValue();
        remove(me, another, null).andExpect(status().isBadRequest());
        remove(me, another, "many").andExpect(status().isBadRequest());
        assertThat(labelRepository.findById(another)).isPresent();
    }

    @Test
    void anOldEditBoxCannotRevertARenameOrColor() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lb-rename@example.com", "이름", "STUDENT", "SOLO");
        long label = labelIds(me).get(1).longValue();

        sendLabel(put("/api/labels/" + label), me,
                "{\"name\":\"숙제\",\"color\":\"teal\",\"previousName\":\"과제\",\"previousColor\":\"purple\"}")
                .andExpect(status().isOk());
        sendLabel(put("/api/labels/" + label), me,
                "{\"name\":\"과제\",\"color\":\"orange\",\"previousName\":\"과제\",\"previousColor\":\"purple\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(LabelService.LABEL_CHANGED));
        Label now = labelRepository.findById(label).orElseThrow();
        assertThat(now.getName()).isEqualTo("숙제");
        assertThat(now.getColor()).isEqualTo("teal");

        sendLabel(put("/api/labels/" + label), me,
                "{\"name\":\"과제\",\"color\":\"orange\",\"previousName\":\"숙제\",\"previousColor\":\"teal\"}")
                .andExpect(status().isOk());
        sendLabel(put("/api/labels/" + label), me, "{\"name\":\"과제2\",\"color\":\"orange\"}")
                .andExpect(status().isBadRequest());
        assertThat(labelRepository.findById(label).orElseThrow().getName()).isEqualTo("과제");
    }

    @Test
    void anOldListCannotRevertTheOrder() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lb-order@example.com", "순서", "STUDENT", "SOLO");
        List<Number> seen = labelIds(me);
        List<Number> reversed = new ArrayList<>(seen);
        java.util.Collections.reverse(reversed);

        sendLabel(put("/api/labels/order"), me, "{\"ids\":" + reversed + ",\"previousIds\":" + seen + "}")
                .andExpect(status().isOk());
        List<Number> swapped = new ArrayList<>(seen);
        java.util.Collections.swap(swapped, 3, 4);
        sendLabel(put("/api/labels/order"), me, "{\"ids\":" + swapped + ",\"previousIds\":" + seen + "}")
                .andExpect(status().isConflict());
        assertThat(labelIds(me)).isEqualTo(reversed);

        sendLabel(put("/api/labels/order"), me, "{\"ids\":" + seen + "}").andExpect(status().isConflict());
        sendLabel(put("/api/labels/order"), me, "{\"ids\":" + seen + ",\"previousIds\":" + reversed + "}")
                .andExpect(status().isOk());
        assertThat(labelIds(me)).isEqualTo(seen);
    }

    @Test
    void twoEditBoxesSavingAtOnce() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lb-race@example.com", "동시", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        long label = labelIds(me).get(0).longValue();

        String name = "수업";
        String color = "blue";
        for (int round = 0; round < 10; round++) {
            String seenName = name;
            String seenColor = color;
            String nameA = "가" + round;
            String nameB = "나" + round;
            List<Callable<Object>> jobs = new ArrayList<>();
            jobs.add(() -> {
                labelService.update(userId, label, nameA, "green", seenName, seenColor);
                return "A";
            });
            jobs.add(() -> {
                labelService.update(userId, label, nameB, "gray", seenName, seenColor);
                return "B";
            });
            List<Object> results = Together.run(jobs);
            long ok = results.stream().filter(r -> r instanceof String).count();
            long conflict = results.stream()
                    .filter(r -> r instanceof LabelRuleException e && e.getStatus().value() == 409).count();
            assertThat(ok).as("round %d %s", round, results).isEqualTo(1);
            assertThat(conflict).isEqualTo(1);
            Label now = labelRepository.findById(label).orElseThrow();
            name = now.getName();
            color = now.getColor();
        }
    }

    @Test
    void taggingAndDeletingAtOnce() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lb-race-del@example.com", "지우기", "STUDENT", "SOLO");
        long userId = userIdOf(me);

        for (int round = 0; round < 10; round++) {
            String labelName = "잠깐" + round;
            labelService.create(userId, labelName, "gray");
            long label = labelRepository.findByUserIdOrderBySortOrderAsc(userId).stream()
                    .filter(l -> l.getName().equals(labelName)).findFirst().orElseThrow().getId();
            LocalDate date = LocalDate.of(2034, 1, 1).plusDays(round);
            List<Callable<Object>> jobs = new ArrayList<>();
            jobs.add(() -> calendarService.setDayLabel(userId, date, label, 0L));
            jobs.add(() -> {
                labelService.delete(userId, label, 0L);
                return "deleted";
            });
            List<Object> results = Together.run(jobs);
            boolean tagged = !(results.get(0) instanceof Exception) && results.get(0) != null;
            boolean deleted = "deleted".equals(results.get(1));
            if (deleted) {
                assertThat(results.get(0)).as("round %d %s", round, results).isNull();
                assertThat(dayLabelRepository.findByUserIdAndLabelDate(userId, date)).isEmpty();
            } else {
                assertThat(tagged).as("round %d %s", round, results).isTrue();
                assertThat(results.get(1)).isInstanceOf(LabelRuleException.class);
                assertThat(labelRepository.findById(label)).isPresent();
                assertThat(dayLabelRepository.findByUserIdAndLabelDate(userId, date)).isPresent();
            }
        }
    }

    @Test
    void someoneElsesLabelStaysHidden() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "lb-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "lb-other@example.com", "남", "STUDENT", "SOLO");
        long ownersLabel = labelIds(owner).get(0).longValue();
        sendLabel(put("/api/labels/" + ownersLabel), other,
                "{\"name\":\"뺏기\",\"color\":\"gray\",\"previousName\":\"수업\",\"previousColor\":\"blue\"}")
                .andExpect(status().isNotFound());
        remove(other, ownersLabel, "0").andExpect(status().isNotFound());
        assertThat(labelRepository.findById(ownersLabel).orElseThrow().getName()).isEqualTo("수업");
        mvc.perform(delete("/api/day-labels/2026-12-24").param("labelId", String.valueOf(ownersLabel))
                        .session(other).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        assertThat(CalendarRuleException.DAY_LABEL_CHANGED).isNotBlank();
    }

}
