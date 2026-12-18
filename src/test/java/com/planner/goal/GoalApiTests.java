package com.planner.goal;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.common.RuleException;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class GoalApiTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private GoalService goalService;

    @Autowired
    private GoalRepository goalRepository;

    private ResultActions send(MockHttpServletRequestBuilder request, MockHttpSession session, String body)
            throws Exception {
        return mvc.perform(request.session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions create(MockHttpSession session, String title, String targetDate) throws Exception {
        String date = targetDate == null ? "" : ",\"targetDate\":\"" + targetDate + "\"";
        return send(post("/api/goals"), session, "{\"title\":\"" + title + "\"" + date + "}");
    }

    private ResultActions done(MockHttpSession session, long id, boolean done) throws Exception {
        return send(put("/api/goals/" + id + "/done"), session, "{\"done\":" + done + "}");
    }

    private ResultActions remove(MockHttpSession session, long id) throws Exception {
        return mvc.perform(delete("/api/goals/" + id).session(session).header(HEADER, "fetch"));
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    @Test
    void createMarkDoneAndDeleteGoals() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "goal-crud@example.com", "목표", "JOB_SEEKER", "SOLO");

        mvc.perform(get("/api/goals").session(me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.goals.length()").value(0))
                .andExpect(jsonPath("$.limit").value(20))
                .andExpect(jsonPath("$.titleMax").value(30));

        create(me, "  토익 900점  ", "2027-03-31")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.goals[0].title").value("토익 900점"))
                .andExpect(jsonPath("$.goals[0].targetDate").value("2027-03-31"))
                .andExpect(jsonPath("$.goals[0].done").value(false));
        create(me, "매일 30분 걷기", null).andExpect(status().isCreated());
        String body = create(me, "자격증 따기", "")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.goals.length()").value(3))
                .andExpect(jsonPath("$.goals[1].targetDate").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.goals[2].targetDate").value(Matchers.nullValue()))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.goals[0].id")).longValue();

        done(me, id, true).andExpect(status().isOk()).andExpect(jsonPath("$.goals[0].done").value(true));
        done(me, id, true).andExpect(status().isOk()).andExpect(jsonPath("$.goals[0].done").value(true));
        LocalDateTime firstDoneAt = goalRepository.findById(id).orElseThrow().getDoneAt();
        assertThat(firstDoneAt).isNotNull();
        done(me, id, false).andExpect(status().isOk()).andExpect(jsonPath("$.goals[0].done").value(false));
        assertThat(goalRepository.findById(id).orElseThrow().getDoneAt()).isNull();

        remove(me, id).andExpect(status().isOk()).andExpect(jsonPath("$.goals.length()").value(2));
        remove(me, id).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("목표를 찾을 수 없습니다."));
        done(me, id, true).andExpect(status().isNotFound());
    }

    @Test
    void rejectsBadTitlesAndDates() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "goal-bad@example.com", "검사", "STUDENT", "SOLO");
        String[][] cases = {
                { "{\"title\":\"   \"}", "목표를 입력해 주세요." },
                { "{}", "목표를 입력해 주세요." },
                { "{\"title\":\"" + "가".repeat(31) + "\"}", "목표는 30자 이하여야 합니다." },
                { "{\"title\":\"...\"}", "목표에는 글자나 숫자가 하나 이상 있어야 합니다." },
                { "{\"title\":\"ㅤ\"}", "목표에는 글자나 숫자가 하나 이상 있어야 합니다." },
                { "{\"title\":\"시험\",\"targetDate\":\"2026-13-01\"}", "날짜가 올바르지 않습니다." },
                { "{\"title\":\"시험\",\"targetDate\":\"2027-02-30\"}", "날짜가 올바르지 않습니다." },
                { "{\"title\":\"시험\",\"targetDate\":\"다음 주\"}", "날짜가 올바르지 않습니다." },
                { "{\"title\":\"시험\",\"targetDate\":\"3000-01-01\"}", "날짜가 올바르지 않습니다." },
        };
        for (String[] c : cases) {
            send(post("/api/goals"), me, c[0])
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(c[1]));
        }
        send(put("/api/goals/1/done"), me, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("다 했는지 골라 주세요."));
        create(me, "운동" + "💪".repeat(28), "2026-01-01").andExpect(status().isCreated());
    }

    @Test
    void sameTitleTwiceIsRejected() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "goal-same@example.com", "같은", "STUDENT", "SOLO");
        create(me, "TOEIC 900", null).andExpect(status().isCreated());
        create(me, " toeic 900 ", "2027-01-01")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 같은 목표가 있습니다."));
        long id = goalRepository.findByUserIdOrderByIdAsc(userIdOf(me)).get(0).getId();
        done(me, id, true).andExpect(status().isOk());
        create(me, "TOEIC 900", null).andExpect(status().isConflict());
    }

    @Test
    void atMostTwentyGoals() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "goal-max@example.com", "최대", "OFFICE_WORKER", "SOLO");
        for (int i = 1; i <= 20; i++) {
            create(me, "목표 " + i, null).andExpect(status().isCreated());
        }
        create(me, "스물한 번째", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("목표는 20개까지 만들 수 있습니다."));
    }

    @Test
    void cannotTouchSomeoneElsesGoals() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "goal-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "goal-other@example.com", "남", "STUDENT", "SOLO");
        String ownerBody = create(owner, "졸업하기", "2028-02-20").andReturn().getResponse().getContentAsString();
        long ownersGoal = ((Number) JsonPath.read(ownerBody, "$.goals[0].id")).longValue();

        done(other, ownersGoal, true).andExpect(status().isNotFound());
        remove(other, ownersGoal).andExpect(status().isNotFound());
        remove(other, 99_999_999L).andExpect(status().isNotFound());
        mvc.perform(get("/api/goals").session(other)).andExpect(jsonPath("$.goals.length()").value(0));

        mvc.perform(get("/api/goals").session(owner))
                .andExpect(jsonPath("$.goals.length()").value(1))
                .andExpect(jsonPath("$.goals[0].done").value(false));
    }

    @Test
    void requestsAtTheSameMomentKeepTheRules() throws Exception {
        long userId = userIdOf(TestAccounts.surveyed(mvc, "goal-race@example.com", "동시", "STUDENT", "SOLO"));
        for (int i = 1; i <= 18; i++) {
            goalService.create(userId, "목표 " + i, null);
        }
        List<Object> results = Together.run(List.of(
                () -> create(userId, "가"),
                () -> create(userId, "나"),
                () -> create(userId, "다"),
                () -> create(userId, "라")));
        assertThat(goalRepository.countByUserId(userId)).isEqualTo(20);
        assertThat(results.stream().filter("ok"::equals).count()).isEqualTo(2);
        assertThat(results.stream().filter(r -> r instanceof RuleException).count()).isEqualTo(2);

        Goal first = goalRepository.findByUserIdOrderByIdAsc(userId).get(0);
        goalService.delete(userId, first.getId());
        Together.run(List.of(() -> create(userId, "같은 목표"), () -> create(userId, "같은 목표")));
        long same = goalRepository.findByUserIdOrderByIdAsc(userId).stream()
                .filter(goal -> goal.getTitle().equals("같은 목표")).count();
        assertThat(same).isEqualTo(1);

        for (int round = 0; round < 10; round++) {
            long id = goalRepository.findByUserIdOrderByIdAsc(userId).get(0).getId();
            List<Object> both = Together.run(List.of(
                    () -> {
                        goalService.changeDone(userId, id, true);
                        return "done";
                    },
                    () -> {
                        goalService.delete(userId, id);
                        return "deleted";
                    }));
            assertThat(both.get(1)).isEqualTo("deleted");
            assertThat(both.get(0)).satisfiesAnyOf(
                    r -> assertThat(r).isEqualTo("done"),
                    r -> assertThat(((RuleException) r).getStatus().value()).isEqualTo(404));
            assertThat(goalRepository.findById(id)).isEmpty();
            goalService.create(userId, "다시 채움 " + round, LocalDate.of(2027, 1, 1));
        }
    }

    private Object create(long userId, String title) {
        goalService.create(userId, title, null);
        return "ok";
    }

    @Test
    void needsLoginAndHeader() throws Exception {
        mvc.perform(get("/api/goals")).andExpect(status().isUnauthorized());

        MockHttpSession me = TestAccounts.surveyed(mvc, "goal-guard@example.com", "문지기", "STUDENT", "SOLO");
        mvc.perform(post("/api/goals").session(me).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"몰래\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/goals").session(me)).andExpect(jsonPath("$.goals.length()").value(0));
    }


    @Test
    void retriesAreScopedAndErrorsAreCorrelated() throws Exception {
        var me = TestAccounts.surveyed(mvc, "goal-retry@example.com", "목표", "STUDENT", "SOLO");
        String body = "{\"title\":\"시험\",\"requestId\":\"retry-1\"}";
        var statuses = Together.run(List.of(
                () -> send(post("/api/goals"), me, body).andReturn().getResponse().getStatus(),
                () -> send(post("/api/goals"), me, body).andReturn().getResponse().getStatus()));
        assertThat(statuses).containsExactlyInAnyOrder(201, 200);
        send(post("/api/goals"), me, body).andExpect(status().isOk()).andExpect(jsonPath("$.goals.length()").value(1));
        var other = TestAccounts.surveyed(mvc, "goal-other-retry@example.com", "목표", "STUDENT", "SOLO");
        send(post("/api/goals"), other, body).andExpect(status().isCreated());
        send(post("/api/goals"), me, "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("title"));
        send(post("/api/goals"), me, body.replace("시험", "여행")).andExpect(status().isConflict());
        var response = send(post("/api/goals"), me, "{").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("request"))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST")).andReturn().getResponse();
        assertThat(response.getHeader("X-Request-ID")).isNotBlank()
                .isEqualTo(JsonPath.<String>read(response.getContentAsString(), "$.requestId"));
        mvc.perform(post("/api/goals").session(me)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN")).andExpect(jsonPath("$.requestId").isNotEmpty());
    }
}
