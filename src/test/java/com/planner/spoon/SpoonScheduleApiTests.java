package com.planner.spoon;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

// 라벨 → 일정 → 완료 → 스푼으로 이어지는 흐름을 화면과 같은 주소로 확인한다
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class SpoonScheduleApiTests {

    @Autowired
    private MockMvc mvc;

    private MockHttpSession session;

    @BeforeEach
    void login() throws Exception {
        session = TestAccounts.signUpAndLogin(mvc, "spoon-" + UUID.randomUUID() + "@example.com", "스푼");
    }

    private String send(MockHttpServletRequestBuilder request, String body, int expected) throws Exception {
        request.session(session).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON);
        if (body != null) {
            request.content(body);
        }
        return mvc.perform(request).andExpect(status().is(expected)).andReturn().getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    private int label(String name) throws Exception {
        String body = send(post("/api/labels"), "{\"name\":\"" + name + "\",\"color\":\"blue\"}", 201);
        List<Integer> ids = JsonPath.read(body, "$.labels[?(@.name=='" + name + "')].id");
        return ids.get(0);
    }

    private static String schedule(String title, String extra) {
        return "{\"date\":\"2026-12-20\",\"endDate\":\"2026-12-20\",\"startTime\":\"09:00\",\"endTime\":\"10:00\","
                + "\"title\":\"" + title + "\",\"privateToMe\":false" + extra + "}";
    }

    private String create(String title, String extra) throws Exception {
        return send(post("/api/schedules/range"), schedule(title, extra), 201);
    }

    private String complete(String scheduleJson, boolean completed) throws Exception {
        int id = JsonPath.read(scheduleJson, "$.id");
        int revision = JsonPath.read(scheduleJson, "$.revision");
        return send(put("/api/schedules/" + id + "/completion"),
                "{\"completed\":" + completed + ",\"revision\":" + revision + "}", 200);
    }

    private static String scheduleOf(String completionJson) {
        return JsonPath.parse((Object) JsonPath.read(completionJson, "$.schedule")).jsonString();
    }

    private static int number(String json, String path) {
        return ((Number) JsonPath.read(json, path)).intValue();
    }

    @Test
    void completingPaysTheHighestLabelOnceAndCancelingKeepsIt() throws Exception {
        int study = label("공부");
        int homework = label("과제");
        String made = create("두 라벨", ",\"labelIds\":[" + study + "," + homework + "]");
        assertThat(number(made, "$.spoonReward")).isEqualTo(4);
        assertThat((List<?>) JsonPath.read(made, "$.labelIds")).hasSize(2);

        String done = complete(made, true);
        assertThat(number(done, "$.grantedSpoons")).isEqualTo(4);
        assertThat((Boolean) JsonPath.read(done, "$.schedule.completed")).isTrue();

        String undone = complete(scheduleOf(done), false);
        assertThat(number(undone, "$.spoons.balance")).isEqualTo(4);

        String again = complete(scheduleOf(undone), true);
        assertThat(number(again, "$.grantedSpoons")).isZero();
        assertThat((Boolean) JsonPath.read(again, "$.alreadyRewarded")).isTrue();
        assertThat(number(send(get("/api/spoons"), null, 200), "$.balance")).isEqualTo(4);
    }

    @Test
    void rewardIsFixedWhenTheScheduleIsMade() throws Exception {
        int study = label("공부");
        String made = create("먼저 만든 일정", ",\"labelIds\":[" + study + "]");
        String changed = send(put("/api/labels/" + study + "/spoon"), "{\"reward\":5}", 200);
        assertThat((List<Integer>) JsonPath.read(changed, "$.labels[?(@.id==" + study + ")].spoonReward"))
                .containsExactly(5);

        // 제목만 고치면 (라벨은 그대로 보내도) 처음 보상을 지킨다
        int id = number(made, "$.id");
        String edited = send(put("/api/schedules/range/" + id),
                schedule("제목 수정", ",\"revision\":0,\"labelIds\":[" + study + "]"), 200);
        assertThat(number(edited, "$.spoonReward")).isEqualTo(3);
        // 라벨을 보내지 않는 예전 화면이 고쳐도 라벨이 사라지지 않는다
        String old = send(put("/api/schedules/range/" + id), schedule("또 수정", ",\"revision\":1"), 200);
        assertThat((List<?>) JsonPath.read(old, "$.labelIds")).hasSize(1);
        // 라벨을 지워도 이미 정한 보상은 남는다
        send(delete("/api/labels/" + study + "?dayCount=0"), null, 200);
        String afterDelete = send(put("/api/schedules/range/" + id),
                schedule("라벨 지운 뒤", ",\"revision\":2,\"labelIds\":[]"), 200);
        assertThat(number(afterDelete, "$.spoonReward")).isEqualTo(3);

        int other = label("수업");
        assertThat(number(create("새 일정", ",\"labelIds\":[" + other + "]"), "$.spoonReward")).isEqualTo(2);
    }

    @Test
    void schedulesOnTheSameDayKeepTheirOwnLabels() throws Exception {
        int homework = label("과제");
        int study = label("공부");
        String first = create("일정1", ",\"labelIds\":[" + homework + "]");
        String second = create("일정2", ",\"labelIds\":[" + study + "]");
        assertThat(number(second, "$.spoonReward")).isEqualTo(3);

        // 일정2만 '기타'로 바꾸면 보상이 없어지고, 일정1은 그대로다
        String other = ",\"revision\":0,\"labelIds\":[],\"customLabelName\":\"독서\",\"customLabelColor\":\"teal\"";
        String path = "/api/schedules/range/" + number(second, "$.id");
        assertThat(number(send(put(path), schedule("일정2", other), 200), "$.spoonReward")).isZero();
        String month = send(get("/api/calendar?month=2026-12"), null, 200);
        assertThat((List<String>) JsonPath.read(month, "$.schedules[?(@.title=='일정2')].customLabelName")).containsExactly("독서");
        assertThat((List<Integer>) JsonPath.read(month, "$.schedules[?(@.title=='일정1')].labelIds[0]")).containsExactly(homework);
        assertThat((List<?>) JsonPath.read(month, "$.dayLabels")).isEmpty();

        // 말하지 않으면 그대로, 빈 이름이면 뗀다. 이름이 길거나 색이 없으면 거절한다
        assertThat((String) JsonPath.read(send(put(path), schedule("일정2", ",\"revision\":1"), 200), "$.customLabelColor")).isEqualTo("teal");
        send(put(path), schedule("일정2", ",\"revision\":2,\"customLabelName\":\"열한글자가넘는긴이름이에요\",\"customLabelColor\":\"teal\""), 400);
        send(put(path), schedule("일정2", ",\"revision\":2,\"customLabelName\":\"독서\""), 400);
        String cleared = send(put(path), schedule("일정2", ",\"revision\":2,\"customLabelName\":\"\""), 200);
        assertThat((String) JsonPath.read(cleared, "$.customLabelName")).isNull();
    }

    @Test
    void teamSeesTheScheduleLabelButNotTheOtherName() throws Exception {
        int study = label("공부");
        create("보이는 일정", ",\"labelIds\":[" + study + "]");
        create("기타 일정", ",\"customLabelName\":\"비밀이름\",\"customLabelColor\":\"teal\"");
        send(post("/api/schedules/range"), schedule("숨긴 일정", ",\"labelIds\":[" + study + "]")
                .replace("\"privateToMe\":false", "\"privateToMe\":true"), 201);
        String team = send(post("/api/teams"), "{\"name\":\"스푼 팀\"}", 201);
        String code = ((List<String>) JsonPath.read(team, "$..inviteCode")).get(0);

        session = TestAccounts.signUpAndLogin(mvc, "mate-" + UUID.randomUUID() + "@example.com", "동료");
        send(post("/api/teams/join"), "{\"inviteCode\":\"" + code + "\"}", 200);
        String month = send(get("/api/teams/calendar?month=2026-12"), null, 200);
        assertThat(month).doesNotContain("비밀이름");
        assertThat((List<Integer>) JsonPath.read(month, "$..schedules[?(@.title=='보이는 일정')].labelId")).containsExactly(study);
        assertThat((List<Integer>) JsonPath.read(month, "$..schedules[?(@.title=='기타 일정')].labelId")).containsExactly(-1);
        assertThat((List<?>) JsonPath.read(month, "$..schedules[?(@.privateToMe==true)].labelId")).containsOnlyNulls();
        assertThat((List<String>) JsonPath.read(month, "$..labels[*].name")).containsExactlyInAnyOrder("기타", "공부");
    }

    @Test
    void scheduleWithoutLabelsCompletesWithoutSpoons() throws Exception {
        String done = complete(create("라벨 없음", ""), true);
        assertThat((Boolean) JsonPath.read(done, "$.schedule.completed")).isTrue();
        assertThat(number(done, "$.spoons.balance")).isZero();
    }

    @Test
    void weeklyLimitPaysTheRestButKeepsTheCompletion() throws Exception {
        int interview = label("면접");
        send(put("/api/labels/" + interview + "/spoon"), "{\"reward\":12}", 200);
        int[] expected = { 12, 12, 12, 12, 2, 0 };
        for (int i = 0; i < expected.length; i++) {
            String done = complete(create("면접 " + i, ",\"labelIds\":[" + interview + "]"), true);
            assertThat(number(done, "$.grantedSpoons")).isEqualTo(expected[i]);
            assertThat((Boolean) JsonPath.read(done, "$.schedule.completed")).isTrue();
        }
    }

    @Test
    void refusesOldRevisionsBadRewardsAndOtherPeoplesThings() throws Exception {
        int study = label("공부");
        send(put("/api/labels/" + study + "/spoon"), "{\"reward\":6}", 400);
        send(put("/api/labels/" + study + "/spoon"), "{}", 400);
        String made = create("내 일정", ",\"labelIds\":[" + study + "]");
        String path = "/api/schedules/" + number(made, "$.id") + "/completion";
        send(put(path), "{\"completed\":true}", 400);
        send(put(path), "{\"completed\":true,\"revision\":9}", 409);

        session = TestAccounts.signUpAndLogin(mvc, "spoon-" + UUID.randomUUID() + "@example.com", "남");
        send(put(path), "{\"completed\":true,\"revision\":0}", 404);
        send(put("/api/labels/" + study + "/spoon"), "{\"reward\":5}", 404);
        // 남의 라벨 번호를 붙이면 빠진다
        assertThat(number(create("남의 라벨", ",\"labelIds\":[" + study + "]"), "$.spoonReward")).isZero();
    }

    @Test
    void repeatedSchedulesCarryTheLabelsAndAreRewardedSeparately() throws Exception {
        int study = label("공부");
        String body = "{\"schedule\":" + schedule("매일 공부", ",\"requestId\":\"" + UUID.randomUUID()
                + "\",\"labelIds\":[" + study + "]") + ",\"repeat\":{\"frequency\":\"DAILY\",\"until\":\"2026-12-22\",\"weekdays\":[]}}";
        send(post("/api/schedules/series"), body, 201);
        String month = send(get("/api/calendar?month=2026-12"), null, 200);
        List<Integer> rewards = JsonPath.read(month, "$.schedules[*].spoonReward");
        assertThat(rewards).containsExactly(3, 3, 3);
    }

}
