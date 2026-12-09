package com.planner.calendar;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.label.Label;
import com.planner.label.LabelRepository;
import com.planner.label.LabelService;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class CalendarApiTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CalendarService calendarService;

    @Autowired
    private LabelService labelService;

    @Autowired
    private LabelRepository labelRepository;

    @Autowired
    private DayLabelRepository dayLabelRepository;

    // 이 세션 회원의 첫 번째 라벨 번호
    private long firstLabelId(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.labels[0].id")).longValue();
    }

    private long secondLabelId(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.labels[1].id")).longValue();
    }

    @Test
    void setChangeAndClearDayLabel() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-label@example.com", "라벨", "SHIFT_WORKER", "SOLO");
        long day = firstLabelId(session);
        long night = secondLabelId(session);

        mvc.perform(put("/api/day-labels/2026-12-09").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"labelId\":" + day + ",\"previousLabelId\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-12-09"))
                .andExpect(jsonPath("$.labelId").value(day));

        // 같은 날짜에 다시 붙이면 바뀐다 (줄이 두 개가 되지 않는다). 화면이 보던 라벨(day)을 같이 보낸다
        mvc.perform(put("/api/day-labels/2026-12-09").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"labelId\":" + night + ",\"previousLabelId\":" + day + "}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.dayLabels.length()").value(1))
                .andExpect(jsonPath("$.dayLabels[0].labelId").value(night));

        // 다른 달에는 보이지 않는다
        mvc.perform(get("/api/calendar").param("month", "2027-01").session(session))
                .andExpect(jsonPath("$.dayLabels.length()").value(0));

        mvc.perform(delete("/api/day-labels/2026-12-09").param("labelId", String.valueOf(night)).session(session)
                        .header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.dayLabels.length()").value(0));
    }

    @Test
    void cannotUseSomeoneElsesLabel() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "cal-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "cal-other@example.com", "남", "STUDENT", "SOLO");
        long ownersLabel = firstLabelId(owner);

        mvc.perform(put("/api/day-labels/2026-12-10").session(other).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"labelId\":" + ownersLabel + ",\"previousLabelId\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("라벨을 다시 골라 주세요."));
    }

    @Test
    void rejectsBadDatesAndMonths() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-bad@example.com", "날짜", "STUDENT", "SOLO");
        long label = firstLabelId(session);

        mvc.perform(get("/api/calendar").param("month", "2026-13").session(session))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/calendar").session(session))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/day-labels/2026-02-30").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"labelId\":" + label + "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createUpdateAndDeleteSchedule() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-sched@example.com", "일정", "OFFICE_WORKER", "SOLO");

        String created = mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"14:00\",\"endTime\":\"15:30\",\"title\":\"  치과  \"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("치과"))
                .andExpect(jsonPath("$.startTime").value("14:00"))
                .andExpect(jsonPath("$.endTime").value("15:30"))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();

        // 끝나는 시각 없이도 만들 수 있다
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"09:00\",\"endTime\":\"\",\"title\":\"회의\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.endTime").value(Matchers.nullValue()));

        // 한 달 치를 읽으면 시작 시각 순서로 나온다
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.schedules.length()").value(2))
                .andExpect(jsonPath("$.schedules[0].title").value("회의"))
                .andExpect(jsonPath("$.schedules[1].title").value("치과"));

        // 고칠 때는 받은 판 번호(처음 0)와 "나만 보기"를 같이 보낸다. 고치면 판 번호가 1 늘어난다
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-10\",\"startTime\":\"10:00\",\"title\":\"치과 (바꿈)\","
                                + "\"privateToMe\":false,\"revision\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-12-10"))
                .andExpect(jsonPath("$.endTime").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.revision").value(1));

        mvc.perform(delete("/api/schedules/" + id).param("revision", "1").session(session).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.schedules.length()").value(1));
    }

    @Test
    void rejectsBadSchedules() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-sched-bad@example.com", "검사", "STUDENT", "SOLO");
        String[][] cases = {
                { "{\"date\":\"2026-12-09\",\"startTime\":\"\",\"title\":\"a\"}", "시작 시각을 입력해 주세요." },
                { "{\"date\":\"2026-12-09\",\"startTime\":\"25:00\",\"title\":\"a\"}",
                        "시작 시각이 올바르지 않습니다. (00:00 ~ 23:59)" },
                // Codex 7번: 24:00 이 그날 00:00 으로 저장됐다
                { "{\"date\":\"2026-12-09\",\"startTime\":\"24:00\",\"title\":\"a\"}",
                        "시작 시각이 올바르지 않습니다. (00:00 ~ 23:59)" },
                { "{\"date\":\"2026-12-09\",\"startTime\":\"9:30\",\"title\":\"a\"}",
                        "시작 시각이 올바르지 않습니다. (00:00 ~ 23:59)" },
                { "{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"endTime\":\"24:00\",\"title\":\"a\"}",
                        "끝나는 시각이 올바르지 않습니다. (00:00 ~ 23:59)" },
                { "{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"endTime\":\"10:00\",\"title\":\"a\"}",
                        "끝나는 시각은 시작 시각과 달라야 합니다." },
                { "{\"date\":\"+10000-01-01\",\"startTime\":\"10:00\",\"title\":\"a\"}", "날짜가 올바르지 않습니다." },
                { "{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"title\":\"   \"}", "일정 제목을 입력해 주세요." },
                { "{\"date\":\"12/09\",\"startTime\":\"10:00\",\"title\":\"a\"}", "날짜가 올바르지 않습니다." },
                { "{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"title\":\"" + "가".repeat(51) + "\"}",
                        "일정 제목은 50자 이하여야 합니다." },
        };
        for (String[] c : cases) {
            mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON).content(c[0]))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(c[1]));
        }
    }

    @Test
    void edgesOfTheDayAndLongTitlesCountedByLetters() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-edge@example.com", "경계", "STUDENT", "SOLO");
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"00:00\",\"endTime\":\"23:59\",\"title\":\"하루 종일\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startTime").value("00:00"))
                .andExpect(jsonPath("$.endTime").value("23:59"));
        // Codex 16번: 제목 글자 수는 사람이 보는 글자로 센다 (이모지 하나 = 한 글자). 51자는 막힌다.
        // (이모지가 섞인 50자가 저장되는지는 MySQL 에서 확인했다. 테스트용 H2 는 VARCHAR 길이를 이모지 하나에 2로 세어서 여기서는 못 본다)
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"09:00\",\"title\":\""
                                + "가".repeat(26) + "😀".repeat(25) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("일정 제목은 50자 이하여야 합니다."));
    }

    // 21번: 일정마다 "나만 보기"를 고를 수 있다. 보내지 않으면 팀원에게 공유하는 일정이다
    @Test
    void privateToMeRoundTrip() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-private@example.com", "비공개", "STUDENT", "TEAM");

        String created = mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-16\",\"startTime\":\"10:00\",\"title\":\"병원\",\"privateToMe\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.privateToMe").value(true))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.schedules[0].title").value("병원"))
                .andExpect(jsonPath("$.schedules[0].privateToMe").value(true));

        // 고칠 때 privateToMe 를 빼고 보내면 공유로 보지 않고 400 이다 (독립 리뷰 E1: 예전에는 공유로 돌아갔다)
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-16\",\"startTime\":\"10:00\",\"title\":\"병원\",\"revision\":0}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.schedules[0].privateToMe").value(true));
        // 끄겠다고 분명히 보내면 공유로 바뀐다
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-16\",\"startTime\":\"10:00\",\"title\":\"병원\","
                                + "\"privateToMe\":false,\"revision\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.privateToMe").value(false));
        // 만들 때는 빼고 보내면 공유다
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-17\",\"startTime\":\"10:00\",\"title\":\"공유\"}"))
                .andExpect(jsonPath("$.privateToMe").value(false));
    }

    @Test
    void reminderChoices() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-remind@example.com", "알림", "STUDENT", "SOLO");

        // 정해 둔 값(5, 10, 30, 60, 1440)이 아니면 400
        for (String bad : new String[] { "0", "7", "-10", "100000" }) {
            mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"title\":\"a\",\"remindMinutes\":" + bad + "}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("알림 시각을 다시 골라 주세요."));
        }

        String created = mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2031-12-09\",\"startTime\":\"10:00\",\"title\":\"발표\",\"remindMinutes\":1440}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.remindMinutes").value(1440))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();

        mvc.perform(get("/api/calendar").param("month", "2031-12").session(session))
                .andExpect(jsonPath("$.schedules[0].remindMinutes").value(1440));

        // 고칠 때 remindMinutes 를 빼고 보내면 알림이 꺼진다
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2031-12-09\",\"startTime\":\"10:00\",\"title\":\"발표\","
                                + "\"privateToMe\":false,\"revision\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remindMinutes").value(Matchers.nullValue()));
    }

    @Test
    void overnightScheduleIsAllowed() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-night@example.com", "야간", "SHIFT_WORKER", "SOLO");

        // 끝나는 시각이 시작보다 이르면 다음 날에 끝나는 일정이다
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"22:00\",\"endTime\":\"07:00\",\"title\":\"나이트 근무\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startTime").value("22:00"))
                .andExpect(jsonPath("$.endTime").value("07:00"));
    }

    @Test
    void rejectsYearsOutOfRange() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-year@example.com", "연도", "STUDENT", "SOLO");

        mvc.perform(get("/api/calendar").param("month", "3000-01").session(session))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/day-labels/+10000-01-01").session(session).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cannotTouchSomeoneElsesSchedule() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "cal-s-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "cal-s-other@example.com", "남", "STUDENT", "SOLO");

        String created = mvc.perform(post("/api/schedules").session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"14:00\",\"title\":\"비밀\"}"))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();

        // 판 번호까지 맞게 보내도 남의 일정은 없는 것처럼 404
        mvc.perform(put("/api/schedules/" + id).session(other).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"14:00\",\"title\":\"바꿈\","
                                + "\"privateToMe\":false,\"revision\":0}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/schedules/" + id).param("revision", "0").session(other).header(HEADER, "fetch"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(other))
                .andExpect(jsonPath("$.schedules.length()").value(0));
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(owner))
                .andExpect(jsonPath("$.schedules[0].title").value("비밀"));
    }

    // Codex 8번: 날짜에 라벨을 붙이는 요청이 "내 라벨이 맞다"고 확인한 뒤 저장하기 전에 설정에서 그 라벨이 지워지면,
    // 지워진 라벨을 가리키는 날짜 줄이 남았다. 두 일 모두 회원 줄을 먼저 잠그므로 차례로 처리되어야 한다
    @Test
    void labelDeletedWhileBeingPutOnADateLeavesNoBrokenRow() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-race@example.com", "경합", "STUDENT", "SOLO");
        String me = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        long userId = ((Number) JsonPath.read(me, "$.id")).longValue();

        for (int round = 0; round < 40; round++) {
            String name = "임시" + round;
            labelService.create(userId, name, "gray");
            long labelId = labelRepository.findByUserIdOrderBySortOrderAsc(userId).stream()
                    .filter(label -> label.getName().equals(name)).map(Label::getId).findFirst().orElseThrow();
            LocalDate date = LocalDate.of(2032, 1, 1).plusDays(round);

            Together.run(List.of(
                    () -> calendarService.setDayLabel(userId, date, labelId),
                    () -> {
                        labelService.delete(userId, labelId);
                        return null;
                    }));

            // 라벨은 지워졌다. 그 날짜에 줄이 남아 있다면 지워진 라벨을 가리키는 것이므로 없어야 한다
            assertThat(labelRepository.findById(labelId)).isEmpty();
            Optional<DayLabel> row = dayLabelRepository.findByUserIdAndLabelDate(userId, date);
            assertThat(row).isEmpty();
        }
    }

    @Test
    void writeRequestsNeedHeaderAndLogin() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-guard@example.com", "문지기", "STUDENT", "SOLO");

        mvc.perform(delete("/api/day-labels/2026-12-09").session(session))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/calendar").param("month", "2026-12"))
                .andExpect(status().isUnauthorized());
    }

}
