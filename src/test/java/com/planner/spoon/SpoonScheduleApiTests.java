package com.planner.spoon;

import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.settingsHeaders;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class SpoonScheduleApiTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate db;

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
        String body = send(post("/api/labels").headers(settingsHeaders(mvc, session)), "{\"name\":\"" + name + "\",\"color\":\"blue\"}", 201);
        List<Integer> ids = JsonPath.read(body, "$.labels[?(@.name=='" + name + "')].id");
        return ids.get(0);
    }

    private String changeReward(int label, String reward, int expected) throws Exception {
        return send(put("/api/labels/" + label + "/spoon").headers(settingsHeaders(mvc, session)),
                "{\"reward\":" + reward + "}", expected);
    }

    private static String with(int label) {
        return ",\"occurrenceLabel\":{\"labelId\":" + label + "}";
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
    void statusReadsDoNotEnrollAndTargetEditsAreLocked() throws Exception {
        assertThat((Boolean) JsonPath.read(send(get("/api/spoons"), null, 200), "$.enrolled")).isFalse();
        assertThat((Boolean) JsonPath.read(send(get("/api/spoons"), null, 200), "$.enrolled")).isFalse();
        assertThat((Boolean) JsonPath.read(send(post("/api/spoons/start"), null, 200), "$.enrolled")).isTrue();
        send(post("/api/spoons/target"), "{\"target\":101}", 400);
        String result = send(post("/api/spoons/target"), "{\"mode\":\"LIGHT\",\"when\":\"TOMORROW\"}", 200);
        assertThat(number(result, "$.growth.target")).isEqualTo(20);
        assertThat(number(result, "$.growth.pendingTarget")).isEqualTo(15);
        send(post("/api/spoons/target"), "{\"mode\":\"FULL\",\"when\":\"NEXT_WEEK\"}", 409);
    }

    @Test
    void creatingMultipleEventsAwardsOnlyOneAchievement() throws Exception {
        create("첫 일정", "");
        create("둘째 일정", "");
        String status = send(get("/api/spoons"), null, 200);
        assertThat(number(status, "$.growth.achievements[0].progress")).isEqualTo(1);
        assertThat(number(status, "$.growth.activity")).isZero();
        assertThat(number(status, "$.growth.hydration")).isZero();
        assertThat(number(status, "$.balance")).isZero();
    }

    @Test
    void completingPaysOnceAndCancelingKeepsIt() throws Exception {
        String made = create("과제 일정", with(label("과제")));
        assertThat(number(made, "$.spoonReward")).isEqualTo(4);

        String done = complete(made, true);
        assertThat(number(done, "$.grantedSpoons")).isEqualTo(4);
        assertThat((Boolean) JsonPath.read(done, "$.schedule.completed")).isTrue();

        String undone = complete(scheduleOf(done), false);
        assertThat(number(undone, "$.spoons.growth.activity")).isEqualTo(4);

        String again = complete(scheduleOf(undone), true);
        assertThat(number(again, "$.grantedSpoons")).isZero();
        assertThat((Boolean) JsonPath.read(again, "$.alreadyRewarded")).isTrue();
        assertThat(number(done, "$.spoons.growth.badges[0].reward")).isEqualTo(2);
        assertThat(number(again, "$.spoons.growth.badges[1].progress")).isEqualTo(1);
        assertThat(number(done, "$.spoons.balance")).isIn(2, 6);
        assertThat(number(send(get("/api/spoons"), null, 200), "$.balance")).isEqualTo(number(done, "$.spoons.balance"));
    }

    @Test
    void rewardIsFixedWhenTheScheduleIsMade() throws Exception {
        int study = label("공부");
        String made = create("먼저 만든 일정", with(study));
        String changed = changeReward(study, "5", 200);
        assertThat((List<Integer>) JsonPath.read(changed, "$.labels[?(@.id==" + study + ")].spoonReward"))
                .containsExactly(5);

        int id = number(made, "$.id");
        String edited = send(put("/api/schedules/range/" + id),
                schedule("제목 수정", ",\"revision\":0" + with(study)), 200);
        assertThat(number(edited, "$.spoonReward")).isEqualTo(3);
        String old = send(put("/api/schedules/range/" + id), schedule("또 수정", ",\"revision\":1"), 200);
        assertThat(number(old, "$.spoonReward")).isEqualTo(3);
        send(delete("/api/labels/" + study + "?dayCount=0").headers(settingsHeaders(mvc, session)), null, 200);
        String afterDelete = send(put("/api/schedules/range/" + id),
                schedule("라벨 지운 뒤", ",\"revision\":2"), 200);
        assertThat(number(afterDelete, "$.spoonReward")).isEqualTo(3);

        int other = label("수업");
        assertThat(number(create("새 일정", with(other)), "$.spoonReward")).isEqualTo(2);
    }

    @Test
    void completingPaysForTheDayLabelChosenAfterTheScheduleWasMade() throws Exception {
        String made = create("라벨보다 먼저 만든 일정", "");
        String unlabeled = create("라벨 없이 끝낸 일정", "");
        assertThat(number(made, "$.spoonReward")).isZero();
        assertThat(number(complete(unlabeled, true), "$.grantedSpoons")).isZero();

        dayLabel(label("과제"), 0);
        // 이 동작이 생기기 전에 날짜 라벨을 붙인 일정에는 0점이 남아 있다.
        db.update("update schedules set spoon_label_id = null, spoon_reward = 0 where id = ?", number(made, "$.id"));
        String done = complete(made, true);
        assertThat(number(done, "$.grantedSpoons")).isEqualTo(4);
        assertThat(number(done, "$.schedule.spoonReward")).isEqualTo(4);
        String again = complete(scheduleOf(complete(scheduleOf(done), false)), true);
        assertThat(number(again, "$.grantedSpoons")).isZero();
    }

    private void dayLabel(int label, int previous) throws Exception {
        send(put("/api/day-labels/2026-12-20"), "{\"labelId\":" + label + ",\"previousLabelId\":" + previous + "}", 200);
    }

    private int shownReward(String made) throws Exception {
        List<Integer> rewards = JsonPath.read(send(get("/api/calendar?month=2026-12"), null, 200),
                "$.schedules[?(@.id==" + number(made, "$.id") + ")].spoonReward");
        return rewards.get(0);
    }

    @Test
    void changingTheDayLabelMovesTheRewardOfSchedulesThatFollowIt() throws Exception {
        int homework = label("과제");
        int study = label("공부");
        String follows = create("날짜 라벨을 따르는 일정", "");
        String own = create("라벨을 고른 일정", with(study));
        String finished = scheduleOf(complete(create("이미 끝낸 일정", ""), true));
        String trashed = create("지웠다가 되살릴 일정", "");
        send(delete("/api/schedules/" + number(trashed, "$.id") + "?revision=0"), null, 204);

        dayLabel(homework, 0);
        send(post("/api/calendar/trash/" + number(trashed, "$.id") + "/restore?revision=1"), null, 204);
        assertThat(shownReward(follows)).isEqualTo(4);
        assertThat(shownReward(trashed)).isEqualTo(4);
        assertThat(shownReward(own)).isEqualTo(3);
        assertThat(shownReward(finished)).isZero();
        assertThat(number(complete(finished, false), "$.schedule.spoonReward")).isEqualTo(4);

        dayLabel(study, homework);
        assertThat(shownReward(follows)).isEqualTo(3);
        send(delete("/api/day-labels/2026-12-20?labelId=" + study), null, 204);
        assertThat(shownReward(follows)).isZero();
        assertThat(shownReward(own)).isEqualTo(3);
        assertThat(number(complete(follows, true), "$.grantedSpoons")).isZero();
    }

    @Test
    void completingKeepsTheRewardOfALabelChosenOnTheSchedule() throws Exception {
        int homework = label("과제");
        String made = create("라벨을 고른 일정", with(homework));
        dayLabel(label("공부"), 0);
        send(delete("/api/labels/" + homework + "?dayCount=0").headers(settingsHeaders(mvc, session)), null, 200);
        assertThat(shownReward(made)).isEqualTo(4);
        assertThat(number(complete(made, true), "$.grantedSpoons")).isEqualTo(4);
    }

    @Test
    void titleEditsKeepTheDeletedLabelRewardUntilTheScheduleLabelChanges() throws Exception {
        int homework = label("과제");
        String kept = create("제목만 수정할 일정", with(homework));
        String dropped = create("라벨을 뗄 일정", with(homework));
        String replaced = create("라벨을 바꿀 일정", with(homework));
        dayLabel(label("공부"), 0);
        send(delete("/api/labels/" + homework + "?dayCount=0").headers(settingsHeaders(mvc, session)), null, 200);

        String edited = send(put("/api/schedules/range/" + number(kept, "$.id")),
                schedule("제목만 수정", ",\"revision\":0"), 200);
        assertThat(shownReward(edited)).isEqualTo(4);
        assertThat(number(complete(edited, true), "$.grantedSpoons")).isEqualTo(4);

        String followsDay = send(put("/api/schedules/range/" + number(dropped, "$.id")),
                schedule("라벨을 뗄 일정", ",\"revision\":0" + with(0)), 200);
        assertThat(number(complete(followsDay, true), "$.grantedSpoons")).isEqualTo(3);
        String changed = send(put("/api/schedules/range/" + number(replaced, "$.id")),
                schedule("라벨을 바꿀 일정", ",\"revision\":0" + with(label("수업"))), 200);
        assertThat(number(complete(changed, true), "$.grantedSpoons")).isEqualTo(2);
    }

    @Test
    void rewardFollowsTheLabelShownOnTheSchedule() throws Exception {
        int homework = label("과제");
        int study = label("공부");
        send(put("/api/day-labels/2026-12-20"), "{\"labelId\":" + homework + ",\"previousLabelId\":0}", 200);

        assertThat(number(create("날짜 라벨", ""), "$.spoonReward")).isEqualTo(4);
        String own = create("따로 정함", with(study));
        assertThat(number(own, "$.spoonReward")).isEqualTo(3);

        String path = "/api/schedules/range/" + number(own, "$.id");
        // labelId -1 = '기타'(직접 적은 이름)
        String other = ",\"occurrenceLabel\":{\"labelId\":-1,\"customName\":\"독서\",\"customColor\":\"teal\"}";
        assertThat(number(send(put(path), schedule("따로 정함", ",\"revision\":0" + other), 200), "$.spoonReward")).isEqualTo(2);
        assertThat(number(send(put(path), schedule("따로 정함", ",\"revision\":1" + with(0)), 200), "$.spoonReward")).isEqualTo(4);
    }

    @Test
    void otherLabelHasItsOwnReward() throws Exception {
        String other = ",\"occurrenceLabel\":{\"labelId\":-1,\"customName\":\"독서\",\"customColor\":\"teal\"}";
        String before = create("바꾸기 전", other);
        assertThat(number(before, "$.spoonReward")).isEqualTo(2);

        changeReward(-1, "6", 400);
        assertThat(number(changeReward(-1, "5", 200), "$.other.spoonReward")).isEqualTo(5);
        assertThat(number(create("바꾼 뒤", other), "$.spoonReward")).isEqualTo(5);
        assertThat(number(complete(before, true), "$.grantedSpoons")).isEqualTo(2);

        int own = label("기타");
        assertThat(number(create("내 기타 라벨", with(own)), "$.spoonReward")).isEqualTo(5);
        String changed = changeReward(own, "3", 200);
        assertThat(number(changed, "$.other.spoonReward")).isEqualTo(3);
        assertThat((List<Integer>) JsonPath.read(changed, "$.labels[?(@.id==" + own + ")].spoonReward")).containsExactly(3);

        String path = "/api/schedules/range/" + number(create("떼기", other), "$.id");
        assertThat(number(send(put(path), schedule("떼기", ",\"revision\":0" + with(0)), 200), "$.spoonReward")).isZero();
    }

    @Test
    void scheduleWithoutLabelsCompletesWithoutSpoons() throws Exception {
        String done = complete(create("라벨 없음", ""), true);
        assertThat((Boolean) JsonPath.read(done, "$.schedule.completed")).isTrue();
        assertThat(number(done, "$.spoons.balance")).isZero();
    }

    @Test
    void activityIsUncappedButPaysOnlyEarnedBadges() throws Exception {
        int interview = label("면접");
        changeReward(interview, "12", 200);
        int[] expected = { 12, 12, 12, 12, 12, 12 };
        for (int i = 0; i < expected.length; i++) {
            String done = complete(create("면접 " + i, with(interview)), true);
            assertThat(number(done, "$.grantedSpoons")).isEqualTo(expected[i]);
            int weekend = number(done, "$.spoons.growth.badges[4].progress") * 4;
            assertThat(number(done, "$.spoons.balance")).isEqualTo(2 + 5 + weekend + (i > 0 ? 3 : 0));
            assertThat((Boolean) JsonPath.read(done, "$.schedule.completed")).isTrue();
        }
    }

    @Test
    void refusesOldRevisionsBadRewardsAndOtherPeoplesThings() throws Exception {
        int study = label("공부");
        changeReward(study, "6", 400);
        changeReward(study, "null", 400);
        String made = create("내 일정", with(study));
        String path = "/api/schedules/" + number(made, "$.id") + "/completion";
        send(put(path), "{\"completed\":true}", 400);
        send(put(path), "{\"completed\":true,\"revision\":9}", 409);

        session = TestAccounts.signUpAndLogin(mvc, "spoon-" + UUID.randomUUID() + "@example.com", "남");
        send(put(path), "{\"completed\":true,\"revision\":0}", 404);
        changeReward(study, "5", 404);
        send(post("/api/schedules/range"), schedule("남의 라벨", with(study)), 400);
    }

    @Test
    void repeatedSchedulesCarryTheLabelsAndAreRewardedSeparately() throws Exception {
        int study = label("공부");
        String body = "{\"schedule\":" + schedule("매일 공부", ",\"requestId\":\"" + UUID.randomUUID() + "\"")
                + ",\"repeat\":{\"frequency\":\"DAILY\",\"until\":\"2026-12-22\",\"weekdays\":[]" + with(study) + "}}";
        send(post("/api/schedules/series"), body, 201);
        String month = send(get("/api/calendar?month=2026-12"), null, 200);
        List<Integer> rewards = JsonPath.read(month, "$.schedules[*].spoonReward");
        assertThat(rewards).containsExactly(3, 3, 3);
    }

}
