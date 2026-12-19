package com.planner.calendar;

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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ScheduleLabelApiTests {

    @Autowired
    private MockMvc mvc;

    private MockHttpSession session;

    @BeforeEach
    void login() throws Exception {
        session = TestAccounts.signUpAndLogin(mvc, "label-" + UUID.randomUUID() + "@example.com", "라벨");
    }

    private String send(MockHttpServletRequestBuilder request, String body, int expected) throws Exception {
        request.session(session).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON);
        if (body != null) {
            request.content(body);
        }
        return mvc.perform(request).andExpect(status().is(expected)).andReturn().getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    // 라벨 생성·삭제에는 설정 변경과 같은 본인 확인이 필요하다.
    private int label(String name) throws Exception {
        String body = send(post("/api/labels").headers(settingsHeaders(mvc, session)), "{\"name\":\"" + name + "\",\"color\":\"blue\"}", 201);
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

    private static int number(String json, String path) {
        return ((Number) JsonPath.read(json, path)).intValue();
    }

    private static String own(int labelId) {
        return ",\"occurrenceLabel\":{\"labelId\":" + labelId + "}";
    }

    private static String other(String name) {
        return ",\"occurrenceLabel\":{\"labelId\":-1,\"customName\":\"" + name + "\",\"customColor\":\"teal\"}";
    }

    private String month() throws Exception {
        return send(get("/api/calendar?month=2026-12"), null, 200);
    }

    @Test
    void schedulesOnTheSameDayKeepTheirOwnLabels() throws Exception {
        int homework = label("과제");
        int study = label("공부");
        create("일정1", own(homework));
        String second = create("일정2", own(study));
        assertThat(number(second, "$.occurrenceLabel.labelId")).isEqualTo(study);
        assertThat((Object) JsonPath.read(create("일정3", ""), "$.occurrenceLabel")).isNull();

        String path = "/api/schedules/range/" + number(second, "$.id");
        send(put(path), schedule("일정2", ",\"revision\":0" + other("독서")), 200);
        String month = month();
        assertThat((List<String>) JsonPath.read(month, "$.schedules[?(@.title=='일정2')].occurrenceLabel.customName")).containsExactly("독서");
        assertThat((List<Integer>) JsonPath.read(month, "$.schedules[?(@.title=='일정1')].occurrenceLabel.labelId")).containsExactly(homework);
        assertThat((List<?>) JsonPath.read(month, "$.dayLabels")).isEmpty();

        String kept = send(put(path), schedule("일정2", ",\"revision\":1"), 200);
        assertThat((String) JsonPath.read(kept, "$.occurrenceLabel.customColor")).isEqualTo("teal");
        send(put(path), schedule("바뀌면 안 됨", ",\"revision\":2" + other("열한글자가넘는긴이름이에요")), 400);
        send(put(path), schedule("바뀌면 안 됨", ",\"revision\":2" + own(999999999)), 400);
        assertThat(month()).doesNotContain("바뀌면 안 됨").contains("독서");

        // labelId가 0이면 일정에 따로 붙인 라벨만 뗀다.
        String cleared = send(put(path), schedule("일정2", ",\"revision\":2" + own(0)), 200);
        assertThat((Object) JsonPath.read(cleared, "$.occurrenceLabel")).isNull();

        send(delete("/api/labels/" + homework + "?dayCount=0").headers(settingsHeaders(mvc, session)), null, 200);
        assertThat((List<?>) JsonPath.read(month(), "$.schedules")).hasSize(3);
    }

    @Test
    void teamSeesSchedulesWithoutPersonalLabels() throws Exception {
        int study = label("공부");
        int hiddenLabel = label("비밀");
        create("보이는 일정", own(study));
        create("기타 일정", other("비밀이름"));
        send(post("/api/schedules/range"), schedule("숨긴 일정", own(hiddenLabel))
                .replace("\"privateToMe\":false", "\"privateToMe\":true"), 201);
        send(post("/api/schedules/series"), "{\"schedule\":" + schedule("반복 일정", ",\"requestId\":\"" + UUID.randomUUID() + "\"")
                + ",\"repeat\":{\"frequency\":\"DAILY\",\"until\":\"2026-12-21\",\"weekdays\":[]" + own(study) + "}}", 201);
        String team = send(post("/api/teams"), "{\"name\":\"라벨 팀\"}", 201);
        String code = ((List<String>) JsonPath.read(team, "$..inviteCode")).get(0);

        session = TestAccounts.signUpAndLogin(mvc, "mate-" + UUID.randomUUID() + "@example.com", "동료");
        send(post("/api/teams/join"), "{\"inviteCode\":\"" + code + "\"}", 200);
        String month = send(get("/api/teams/calendar?month=2026-12"), null, 200);
        assertThat(month).doesNotContain("비밀이름", "공부", "숨긴 일정", "labelId", "occurrenceLabel");
        assertThat((List<String>) JsonPath.read(month, "$..schedules[*].title"))
                .containsExactlyInAnyOrder("보이는 일정", "기타 일정", "비공개 일정", "반복 일정", "반복 일정");
        assertThat((List<?>) JsonPath.read(month, "$..labels[*]")).isEmpty();
    }
}
