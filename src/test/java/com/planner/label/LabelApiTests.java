package com.planner.label;

import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class LabelApiTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private LabelService labelService;

    @Autowired
    private LabelRepository labelRepository;

    private ResultActions sendLabel(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            MockHttpSession session, String body) throws Exception {
        return send(request.headers(settingsHeaders(mvc, session)), session, body);
    }

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            MockHttpSession session, String body) throws Exception {
        return mvc.perform(request.session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions create(MockHttpSession session, String name, String color) throws Exception {
        return sendLabel(post("/api/labels"), session, "{\"name\":\"" + name + "\",\"color\":\"" + color + "\"}");
    }

    private List<Number> labelIds(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/settings").session(session).headers(settingsHeaders(mvc, session))).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.labels[*].id");
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    @Test
    void createChangeAndDeleteALabel() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lab-crud@example.com", "라벨", "SHIFT_WORKER", "SOLO");

        String created = create(me, "  야근  ", "orange")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.labels.length()").value(7))
                .andExpect(jsonPath("$.labels[6].name").value("야근"))
                .andExpect(jsonPath("$.labels[6].color").value("orange"))
                .andExpect(jsonPath("$.limit").value(20))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.labels[6].id")).longValue();

        sendLabel(put("/api/labels/" + id), me,
                "{\"name\":\"야간 근무\",\"color\":\"teal\",\"previousName\":\"야근\",\"previousColor\":\"orange\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.labels[6].name").value("야간 근무"))
                .andExpect(jsonPath("$.labels[6].color").value("teal"));

        for (String date : new String[] { "2026-12-09", "2026-12-10" }) {
            send(put("/api/day-labels/" + date), me, "{\"labelId\":" + id + ",\"previousLabelId\":0}")
                    .andExpect(status().isOk());
        }
        long otherLabel = labelIds(me).get(0).longValue();
        send(put("/api/day-labels/2026-12-11"), me, "{\"labelId\":" + otherLabel + ",\"previousLabelId\":0}")
                .andExpect(status().isOk());
        mvc.perform(get("/api/settings").session(me).headers(settingsHeaders(mvc, me)))
                .andExpect(jsonPath("$.labels[6].dayCount").value(2))
                .andExpect(jsonPath("$.labels[0].dayCount").value(1));

        mvc.perform(delete("/api/labels/" + id).param("dayCount", "2").session(me).headers(settingsHeaders(mvc, me)).header(HEADER, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.labels.length()").value(6));
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(me))
                .andExpect(jsonPath("$.dayLabels.length()").value(1))
                .andExpect(jsonPath("$.dayLabels[0].date").value("2026-12-11"));
    }

    @Test
    void rejectsBadNamesAndColors() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lab-bad@example.com", "검사", "STUDENT", "SOLO");
        String[][] cases = {
                { "{\"name\":\"   \",\"color\":\"blue\"}", "라벨 이름을 입력해 주세요." },
                { "{\"color\":\"blue\"}", "라벨 이름을 입력해 주세요." },
                { "{\"name\":\"" + "가".repeat(11) + "\",\"color\":\"blue\"}", "라벨 이름은 10자 이하여야 합니다." },
                { "{\"name\":\"새 라벨\",\"color\":\"red\"}", "색을 다시 골라 주세요." },
                { "{\"name\":\"새 라벨\"}", "색을 다시 골라 주세요." },
        };
        for (String[] c : cases) {
            sendLabel(post("/api/labels"), me, c[0])
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(c[1]));
        }
    }

    @Test
    void namesMustBeDifferent() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lab-same@example.com", "이름", "STUDENT", "SOLO");
        List<Number> ids = labelIds(me);

        create(me, "수업", "blue")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 같은 이름의 라벨이 있습니다."));
        create(me, "Gym", "green").andExpect(status().isCreated());
        create(me, "gym", "green").andExpect(status().isConflict());
        sendLabel(put("/api/labels/" + ids.get(1)), me,
                "{\"name\":\"수업\",\"color\":\"purple\",\"previousName\":\"과제\",\"previousColor\":\"purple\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 같은 이름의 라벨이 있습니다."));
        sendLabel(put("/api/labels/" + ids.get(0)), me,
                "{\"name\":\"수업\",\"color\":\"gray\",\"previousName\":\"수업\",\"previousColor\":\"blue\"}")
                .andExpect(status().isOk());
    }

    @Test
    void atMostTwentyLabels() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lab-max@example.com", "최대", "STUDENT", "SOLO");
        for (int i = 1; i <= 15; i++) {
            create(me, "라벨" + i, "gray").andExpect(status().isCreated());
        }
        create(me, "스물한번째", "gray")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("라벨은 20개까지 만들 수 있습니다."));
    }

    @Test
    void cannotTouchSomeoneElsesLabels() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "lab-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "lab-other@example.com", "남", "STUDENT", "SOLO");
        List<Number> ownersIds = labelIds(owner);
        long ownersLabel = ownersIds.get(0).longValue();

        sendLabel(put("/api/labels/" + ownersLabel), other,
                "{\"name\":\"뺏기\",\"color\":\"gray\",\"previousName\":\"수업\",\"previousColor\":\"blue\"}")
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/labels/" + ownersLabel).param("dayCount", "0").session(other).headers(settingsHeaders(mvc, other)).header(HEADER, "fetch"))
                .andExpect(status().isNotFound());
        sendLabel(put("/api/labels/order"), other, "{\"ids\":" + ownersIds + ",\"previousIds\":" + labelIds(other) + "}")
                .andExpect(status().isConflict());

        mvc.perform(get("/api/settings").session(owner).headers(settingsHeaders(mvc, owner)))
                .andExpect(jsonPath("$.labels.length()").value(5))
                .andExpect(jsonPath("$.labels[0].name").value("수업"));
    }

    @Test
    void reorderLabels() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lab-order@example.com", "순서", "STUDENT", "SOLO");
        List<Number> ids = labelIds(me);
        List<Number> reversed = new ArrayList<>(ids);
        java.util.Collections.reverse(reversed);

        sendLabel(put("/api/labels/order"), me, "{\"ids\":" + reversed + ",\"previousIds\":" + ids + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.labels[0].name").value("휴일"))
                .andExpect(jsonPath("$.labels[4].name").value("수업"));
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(me))
                .andExpect(jsonPath("$.labels[0].name").value("휴일"));

        sendLabel(put("/api/labels/order"), me, "{\"ids\":" + ids.subList(0, 4) + ",\"previousIds\":" + reversed + "}")
                .andExpect(status().isConflict());
        List<Number> doubled = new ArrayList<>(ids.subList(0, 4));
        doubled.add(ids.get(0));
        sendLabel(put("/api/labels/order"), me, "{\"ids\":" + doubled + ",\"previousIds\":" + reversed + "}")
                .andExpect(status().isConflict());
        sendLabel(put("/api/labels/order"), me, "{}")
                .andExpect(status().isConflict());
    }

    @Test
    void doubleClicksDoNotBreakTheRules() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lab-race@example.com", "동시", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        for (int i = 1; i <= 13; i++) {
            create(me, "라벨" + i, "gray").andExpect(status().isCreated());
        }
        runTogether(List.of(
                () -> labelService.create(userId, "가", "blue"),
                () -> labelService.create(userId, "나", "blue"),
                () -> labelService.create(userId, "다", "blue"),
                () -> labelService.create(userId, "라", "blue")));
        assertThat(labelRepository.countByUserId(userId)).isEqualTo(20);

        long someId = labelRepository.findByUserIdOrderBySortOrderAsc(userId).get(19).getId();
        labelService.delete(userId, someId);
        runTogether(List.of(
                () -> labelService.create(userId, "같은이름", "blue"),
                () -> labelService.create(userId, "같은이름", "blue")));
        long same = labelRepository.findByUserIdOrderBySortOrderAsc(userId).stream()
                .filter(label -> label.getName().equals("같은이름")).count();
        assertThat(same).isEqualTo(1);
    }

    private void runTogether(List<Runnable> jobs) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(jobs.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (Runnable job : jobs) {
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    job.run();
                } catch (LabelRuleException | DataIntegrityViolationException e) {
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> future : futures) {
            future.get();
        }
        pool.shutdown();
    }

    @Test
    void needsHeader() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lab-guard@example.com", "문지기", "STUDENT", "SOLO");
        mvc.perform(post("/api/labels").session(me).headers(settingsHeaders(mvc, me))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"몰래\",\"color\":\"blue\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/labels").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"몰래\",\"color\":\"blue\"}"))
                .andExpect(status().isUnauthorized());
    }


    @Test
    void replaysLabelCreation() throws Exception {
        var me = TestAccounts.surveyed(mvc, "label-retry@example.com", "라벨", "STUDENT", "SOLO");
        String body = "{\"name\":\"재시도\",\"color\":\"blue\",\"requestId\":\"retry-1\"}";
        sendLabel(post("/api/labels"), me, body).andExpect(status().isCreated());
        sendLabel(post("/api/labels"), me, body).andExpect(status().isOk());
        sendLabel(post("/api/labels"), me, body.replace("재시도", "다른")).andExpect(status().isConflict());
    }
}
