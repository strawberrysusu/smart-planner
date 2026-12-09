package com.planner.label;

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

// Codex 3차 9번, 독립 리뷰 C1·C4: 설정 화면을 연 뒤 다른 화면에서 바뀐 것을 모르는 채로 라벨을 지우거나 고치거나 순서를 바꾸면,
// 그사이 바뀐 것이 말없이 사라졌다. 이제 화면은 "자기가 본 것"을 같이 보내고, 서버는 회원 줄을 잠근 뒤 지금과 다르면 409 로 답한다
// - 지우기: 화면이 본 "붙은 날짜 수" (다르면 409 와 지금 날짜 수, 화면은 새 숫자로 다시 묻는다)
// - 이름·색 바꾸기: 화면이 본 이름과 색
// - 순서 바꾸기: 화면이 본 순서 (라벨 번호 목록)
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

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            MockHttpSession session, String body) throws Exception {
        return mvc.perform(request.session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private List<Number> labelIds(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/settings").session(session)).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.labels[*].id");
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions remove(MockHttpSession session, long id, String dayCount) throws Exception {
        var request = delete("/api/labels/" + id).session(session).header(HEADER, "fetch");
        return mvc.perform(dayCount == null ? request : request.param("dayCount", dayCount));
    }

    @Test
    void deletingWithAnOldDayCountAsksAgainWithTheNewNumber() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lb-del-count@example.com", "날짜수", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        long label = labelIds(me).get(3).longValue();

        // 설정 화면은 "안 씀"(0)을 보고 있다. 그사이 다른 화면에서 날짜 3개에 붙였다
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

        // 새 숫자(3)를 보고 다시 지우면 지워지고, 날짜에서도 빠진다
        remove(me, label, "3").andExpect(status().isOk());
        assertThat(labelRepository.findById(label)).isEmpty();
        assertThat(dayLabelRepository.findByUserIdAndLabelDateBetween(userId, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 31))).isEmpty();

        // 날짜 수를 보내지 않은 지우기(예전 화면)는 400
        long another = labelIds(me).get(0).longValue();
        remove(me, another, null).andExpect(status().isBadRequest());
        remove(me, another, "many").andExpect(status().isBadRequest());
        assertThat(labelRepository.findById(another)).isPresent();
    }

    @Test
    void anOldEditBoxCannotRevertARenameOrColor() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lb-rename@example.com", "이름", "STUDENT", "SOLO");
        long label = labelIds(me).get(1).longValue(); // 과제, purple

        // 다른 화면에서 "숙제", teal 로 바꿨다
        send(put("/api/labels/" + label), me,
                "{\"name\":\"숙제\",\"color\":\"teal\",\"previousName\":\"과제\",\"previousColor\":\"purple\"}")
                .andExpect(status().isOk());
        // 옛 고치기 칸(과제, purple 을 봄)에서 색만 바꿔 저장 → 409, "숙제"·teal 그대로
        send(put("/api/labels/" + label), me,
                "{\"name\":\"과제\",\"color\":\"orange\",\"previousName\":\"과제\",\"previousColor\":\"purple\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(LabelService.LABEL_CHANGED));
        Label now = labelRepository.findById(label).orElseThrow();
        assertThat(now.getName()).isEqualTo("숙제");
        assertThat(now.getColor()).isEqualTo("teal");

        // 지금 이름·색을 보고 고치면 된다
        send(put("/api/labels/" + label), me,
                "{\"name\":\"과제\",\"color\":\"orange\",\"previousName\":\"숙제\",\"previousColor\":\"teal\"}")
                .andExpect(status().isOk());
        // 본 것을 보내지 않으면(예전 화면) 400
        send(put("/api/labels/" + label), me, "{\"name\":\"과제2\",\"color\":\"orange\"}")
                .andExpect(status().isBadRequest());
        assertThat(labelRepository.findById(label).orElseThrow().getName()).isEqualTo("과제");
    }

    @Test
    void anOldListCannotRevertTheOrder() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lb-order@example.com", "순서", "STUDENT", "SOLO");
        List<Number> seen = labelIds(me);
        List<Number> reversed = new ArrayList<>(seen);
        java.util.Collections.reverse(reversed);

        // 다른 화면에서 거꾸로 바꿨다
        send(put("/api/labels/order"), me, "{\"ids\":" + reversed + ",\"previousIds\":" + seen + "}")
                .andExpect(status().isOk());
        // 옛 화면(처음 순서를 봄)에서 두 개를 바꿔 보내면 → 409, 거꾸로 된 순서 그대로
        List<Number> swapped = new ArrayList<>(seen);
        java.util.Collections.swap(swapped, 3, 4);
        send(put("/api/labels/order"), me, "{\"ids\":" + swapped + ",\"previousIds\":" + seen + "}")
                .andExpect(status().isConflict());
        assertThat(labelIds(me)).isEqualTo(reversed);

        // 본 순서를 보내지 않으면 409 (예전 화면은 새로고침)
        send(put("/api/labels/order"), me, "{\"ids\":" + seen + "}").andExpect(status().isConflict());
        // 지금 순서를 보고 하면 된다
        send(put("/api/labels/order"), me, "{\"ids\":" + seen + ",\"previousIds\":" + reversed + "}")
                .andExpect(status().isOk());
        assertThat(labelIds(me)).isEqualTo(seen);
    }

    // 같은 이름·색을 본 고치기 칸 두 개가 같은 순간에 저장하면 하나만 되고 다른 하나는 409 (10번)
    @Test
    void twoEditBoxesSavingAtOnce() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lb-race@example.com", "동시", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        long label = labelIds(me).get(0).longValue(); // 수업, blue

        String name = "수업";
        String color = "blue";
        for (int round = 0; round < 10; round++) {
            String seenName = name;
            String seenColor = color;
            // 두 칸 모두 본 값과 다른 이름으로 바꾼다 (같은 값으로 "바꾸면" 뒤의 칸이 본 값도 그대로라 둘 다 맞다)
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

    // 날짜에 붙이기와 (옛 숫자로) 라벨 지우기가 같은 순간에 오면: 붙이기가 먼저면 지우기는 409(날짜가 늘었음),
    // 지우기가 먼저면 붙이기는 400(라벨 없음). 본 적 없는 날짜가 말없이 지워지는 일은 없다 (10번)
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
                // 지우기가 먼저: 붙이기는 라벨을 찾지 못했다 (null = 400)
                assertThat(results.get(0)).as("round %d %s", round, results).isNull();
                assertThat(dayLabelRepository.findByUserIdAndLabelDate(userId, date)).isEmpty();
            } else {
                // 붙이기가 먼저: 지우기는 날짜 수가 달라 409, 라벨과 날짜가 그대로
                assertThat(tagged).as("round %d %s", round, results).isTrue();
                assertThat(results.get(1)).isInstanceOf(LabelRuleException.class);
                assertThat(labelRepository.findById(label)).isPresent();
                assertThat(dayLabelRepository.findByUserIdAndLabelDate(userId, date)).isPresent();
            }
        }
    }

    // 남의 라벨은 본 것을 맞게 보내도 404 (있는지조차 알려 주지 않는다)
    @Test
    void someoneElsesLabelStaysHidden() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "lb-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "lb-other@example.com", "남", "STUDENT", "SOLO");
        long ownersLabel = labelIds(owner).get(0).longValue();
        send(put("/api/labels/" + ownersLabel), other,
                "{\"name\":\"뺏기\",\"color\":\"gray\",\"previousName\":\"수업\",\"previousColor\":\"blue\"}")
                .andExpect(status().isNotFound());
        remove(other, ownersLabel, "0").andExpect(status().isNotFound());
        assertThat(labelRepository.findById(ownersLabel).orElseThrow().getName()).isEqualTo("수업");
        // 남의 day 라벨 번호를 써서 "본 라벨"이라고 보내도 내 날짜에는 아무 일도 없다
        mvc.perform(delete("/api/day-labels/2026-12-24").param("labelId", String.valueOf(ownersLabel))
                        .session(other).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        assertThat(CalendarRuleException.DAY_LABEL_CHANGED).isNotBlank();
    }

}
