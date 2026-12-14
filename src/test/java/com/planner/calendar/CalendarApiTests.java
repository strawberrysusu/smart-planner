// ====================================================================================
// 이 파일 한눈에 보기: CalendarApiTests.java
// ====================================================================================
// [한마디로]
// 캘린더 기능(날짜에 라벨 붙이기, 일정 만들기·고치기·지우기)이 약속대로 움직이는지 확인하는
// 테스트 모음이에요. 식당으로 치면 가짜 손님 여러 명을 보내서 "주문을 넣으면 제대로 받는지,
// 잘못 적은 주문서는 돌려보내는지, 남의 주문은 건드리지 못하는지"를 미리 점검하는 거예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 사람이 매번 눌러 보지 않아도 돼요.
//
// [이 파일이 확인하는 것]
// - 날짜에 라벨을 붙이고, 바꾸고, 떼는 것
// - 남의 라벨은 쓸 수 없다는 것
// - 잘못된 날짜, 달, 시각, 제목, 알림 값은 400 으로 돌려보낸다는 것
// - 일정을 만들고, 고치고, 지우는 것 (나만 보기, 알림, 밤샘 일정 포함)
// - 남의 일정은 고치거나 지울 수 없다는 것
// - 라벨을 붙이는 일과 지우는 일이 동시에 와도 깨진 줄이 남지 않는다는 것
// - 로그인과 요청 머리말(X-Requested-With)이 없으면 막힌다는 것
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 테스트 → 가짜 요청(MockMvc) → CalendarController → CalendarService → 임시 DB
// 회원 만들기는 TestAccounts, 여러 일을 동시에 시작하는 것은 Together 가 도와줘요.
//
// [이 파일에 나오는 낯선 말]
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - andExpect(...), assertThat(...): "결과가 이래야 한다"고 확인하는 줄이에요.
//   다르면 테스트가 실패(빨간색)해요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을 짝지어 적어요.
// - 라벨: 날짜에 붙이는 색깔 이름표예요. (예: 주간, 야간) 설문에서 고른 상황에 맞춰 기본 라벨이 생겨요.
// - 판 번호(revision): 일정이 고쳐질 때마다 1씩 올라가는 번호예요. 화면이 받은 번호와 지금 번호가
//   다르면 "그사이 다른 화면에서 바뀌었다"는 뜻이라 서버가 막아요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 calendar 폴더(패키지)에 있어요. 캘린더 코드와 같은 이름의 폴더를 테스트 쪽에도 두어서
// 캘린더 테스트를 한곳에 모아 둔 거예요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - static import: 앞에 클래스 이름을 붙이지 않고 get(...), status() 처럼 바로 쓰게 해 줘요.
// - get, post, put, delete: 가짜 요청의 종류를 고르는 도구. jsonPath, status: 응답을 확인하는 도구
// - assertThat: "이 값이 이래야 한다"고 확인하는 도구 (AssertJ)
// - JsonPath: 응답 글자(JSON)에서 원하는 값을 꺼내는 도구
// - TestAccounts, Together: 이 프로젝트의 테스트 도우미들 (support 폴더)
// - Label, LabelRepository, LabelService: 라벨 카드, 라벨을 꺼내는 창고 담당, 라벨 일을 하는 주방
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

// 이 클래스에 붙은 세 이름표(어노테이션)가 테스트 환경을 만들어 줘요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요. 진짜 서버와 같은 부품이 다 떠요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
//   그래서 테스트를 아무리 돌려도 진짜 데이터는 건드리지 않아요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class CalendarApiTests {

    // 가짜 요청을 보내는 도구예요. 스프링이 만들어서 넣어 줘요(@Autowired).
    @Autowired
    private MockMvc mvc;

    // 아래 셋은 "동시에 오는 요청" 테스트에서 서버 안의 주방과 창고를 직접 부르려고 받아 둔 거예요.
    // 캘린더 주방(일정과 날짜 라벨을 처리하는 곳)
    @Autowired
    private CalendarService calendarService;

    // 라벨 주방(라벨을 만들고 지우는 곳)
    @Autowired
    private LabelService labelService;

    // 라벨 창고 담당(DB 에서 라벨을 꺼내는 곳)
    @Autowired
    private LabelRepository labelRepository;

    // 날짜에 붙은 라벨 줄을 꺼내는 창고 담당
    @Autowired
    private DayLabelRepository dayLabelRepository;

    // 이 세션 회원의 첫 번째 라벨 번호
    // 한 달 치 캘린더를 불러서 응답 안의 labels 목록 맨 앞 줄의 id 를 꺼내요.
    // 설문을 마친 회원에게는 기본 라벨이 만들어져 있어서, 테스트가 라벨을 따로 만들지 않아도 돼요.
    private long firstLabelId(MockHttpSession session) throws Exception {
        // 가짜 GET 요청을 보내고, 돌아온 응답의 본문을 글자로 받아요. .session(...) 은 로그인한 사람의 번호표예요.
        String body = mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andReturn().getResponse().getContentAsString();
        // "$.labels[0].id" 는 "맨 위 칸(JSON) 안의 labels 목록, 첫 번째 줄의 id"라는 뜻이에요.
        return ((Number) JsonPath.read(body, "$.labels[0].id")).longValue();
    }

    // 위와 같은 방식으로 두 번째 라벨 번호를 꺼내요. ([1] 은 둘째 줄이에요. 번호는 0부터 세요)
    private long secondLabelId(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.labels[1].id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 날짜의 라벨을 붙이고, 바꾸고, 뗄 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 날짜에 라벨을 붙이면 저장되고, 같은 날짜에 다시 붙이면 줄이 늘지 않고 바뀌어요.
    //   다른 달에는 보이지 않고, 떼면 사라져요.
    // [왜 이 테스트가 있나요] 라벨의 기본 흐름이 깨지면 캘린더 화면이 쓸모없어져요.
    //   "바꿨더니 줄이 두 개가 됨" 같은 실수도 여기서 잡혀요.
    // [따라가 보기] 1) 회원을 만들고 라벨 둘을 고름 2) 12월 9일에 첫 라벨 붙임
    //   3) 둘째 라벨로 바꿈 4) 12월 목록에는 1개, 1월 목록에는 0개 5) 떼면 0개
    @Test
    void setChangeAndClearDayLabel() throws Exception {
        // 준비. 설문까지 마친 회원 한 명을 만들어요. 로그인된 세션(번호표)이 돌아와요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-label@example.com", "라벨", "SHIFT_WORKER", "SOLO");
        // 이 회원의 첫째, 둘째 라벨 번호예요. 이름을 day(주간), night(야간)으로 불러요.
        long day = firstLabelId(session);
        long night = secondLabelId(session);

        // 실행과 확인 1. PUT(고쳐 주세요) 요청으로 12월 9일에 첫 라벨을 붙여요.
        // header(HEADER, "fetch") 는 "화면이 보낸 요청"이라는 표시예요. 없으면 문지기가 403 으로 막아요.
        // content(...) 는 요청 본문에 실을 JSON 이에요. previousLabelId 0 은 "그 날짜에 보던 라벨이 없었다"예요.
        mvc.perform(put("/api/day-labels/2026-12-09").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"labelId\":" + day + ",\"previousLabelId\":0}"))
                // status().isOk() 는 응답 번호가 200(잘 됐어요)이어야 한다는 확인이에요.
                .andExpect(status().isOk())
                // jsonPath("$.date") 는 응답 JSON 안의 date 칸을 가리켜요. 그 값이 같아야 통과해요.
                .andExpect(jsonPath("$.date").value("2026-12-09"))
                .andExpect(jsonPath("$.labelId").value(day));

        // 같은 날짜에 다시 붙이면 바뀐다 (줄이 두 개가 되지 않는다). 화면이 보던 라벨(day)을 같이 보낸다
        mvc.perform(put("/api/day-labels/2026-12-09").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"labelId\":" + night + ",\"previousLabelId\":" + day + "}"))
                .andExpect(status().isOk());

        // 12월 캘린더를 읽어요. length() 는 목록의 길이이니, 날짜 라벨 줄이 딱 1개이고 그것이 야간이어야 해요.
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.dayLabels.length()").value(1))
                .andExpect(jsonPath("$.dayLabels[0].labelId").value(night));

        // 다른 달에는 보이지 않는다
        mvc.perform(get("/api/calendar").param("month", "2027-01").session(session))
                .andExpect(jsonPath("$.dayLabels.length()").value(0));

        // 라벨 떼기. DELETE(지워 주세요) 요청에 지금 붙은 라벨 번호를 주소 뒤(?labelId=...)로 보내요.
        // 204(잘 됐고 돌려줄 내용은 없어요)가 와야 해요.
        mvc.perform(delete("/api/day-labels/2026-12-09").param("labelId", String.valueOf(night)).session(session)
                        .header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        // 떼고 나면 12월 목록이 비어요.
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.dayLabels.length()").value(0));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 남의 라벨은 쓸 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 다른 회원의 라벨 번호를 보내면 400 과 "라벨을 다시 골라 주세요." 가 돌아와요.
    // [왜 이 테스트가 있나요] 번호만 알면 남의 라벨을 가져다 쓸 수 있게 되는 실수를 막아요.
    // [따라가 보기] 1) 회원 둘을 만듦 2) 두 번째 회원이 첫 번째 회원의 라벨 번호로 요청 3) 400
    @Test
    void cannotUseSomeoneElsesLabel() throws Exception {
        // 회원 두 명이에요. owner(주인)와 other(남). 세션이 각자의 번호표예요.
        MockHttpSession owner = TestAccounts.surveyed(mvc, "cal-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "cal-other@example.com", "남", "STUDENT", "SOLO");
        long ownersLabel = firstLabelId(owner);

        // 남(other)의 번호표로 주인의 라벨 번호를 붙여 달라고 해요. 서버는 "내 라벨이 아니다"라며 막아야 해요.
        // status().isBadRequest() 는 응답 번호가 400 이어야 한다는 확인이에요.
        mvc.perform(put("/api/day-labels/2026-12-10").session(other).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"labelId\":" + ownersLabel + ",\"previousLabelId\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("라벨을 다시 골라 주세요."));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 잘못된 날짜와 달은 400
    // ------------------------------------------------------------------------------
    // [지키는 약속] 없는 달(13월), 달을 빼먹은 요청, 없는 날(2월 30일)은 400 으로 돌려보내요.
    // [왜 이 테스트가 있나요] 이런 값이 안쪽까지 들어가면 500(서버 고장)이 나거나 이상한 날짜가 저장돼요.
    // [따라가 보기] 1) 회원을 만듦 2) 잘못된 요청 세 개를 차례로 보냄 3) 모두 400
    @Test
    void rejectsBadDatesAndMonths() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-bad@example.com", "날짜", "STUDENT", "SOLO");
        long label = firstLabelId(session);

        // 2026년 13월은 없어요.
        mvc.perform(get("/api/calendar").param("month", "2026-13").session(session))
                .andExpect(status().isBadRequest());
        // month 를 아예 보내지 않아도 400 이에요.
        mvc.perform(get("/api/calendar").session(session))
                .andExpect(status().isBadRequest());
        // 2월 30일은 달력에 없어요. (previousLabelId 가 없어도 날짜부터 검사해서 400 이 나와요)
        mvc.perform(put("/api/day-labels/2026-02-30").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"labelId\":" + label + "}"))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 일정을 만들고, 고치고, 지울 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 일정을 만들면 201 이고, 제목 앞뒤 빈칸은 떼요. 끝나는 시각은 비워도 돼요.
    //   한 달 치를 읽으면 시작 시각 순서로 나와요. 고치면 판 번호가 1 늘고, 지우면 사라져요.
    // [왜 이 테스트가 있나요] 일정은 이 서비스의 가장 기본 기능이라, 하나라도 깨지면 바로 눈에 띄어요.
    // [따라가 보기] 1) 14시 일정 생성 2) 끝 시각 없는 9시 일정 생성 3) 목록은 9시, 14시 순서
    //   4) 14시 일정을 10시로 고침 5) 지움 6) 목록에 1개 남음
    @Test
    void createUpdateAndDeleteSchedule() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-sched@example.com", "일정", "OFFICE_WORKER", "SOLO");

        // POST(새로 만들어 주세요)로 일정을 만들어요. 제목 "  치과  " 에는 일부러 앞뒤 빈칸을 넣었어요.
        // 응답 번호는 201(새로 만들었어요)이고, 제목은 빈칸이 떨어진 "치과" 여야 해요.
        // andReturn() 으로 응답을 받아 두면 방금 만든 일정의 번호(id)를 꺼낼 수 있어요.
        String created = mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"14:00\",\"endTime\":\"15:30\",\"title\":\"  치과  \"}"))
                // 응답 번호 201, 앞뒤 빈칸이 떨어진 제목, 보낸 그대로의 시각이 돌아와야 해요.
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("치과"))
                .andExpect(jsonPath("$.startTime").value("14:00"))
                .andExpect(jsonPath("$.endTime").value("15:30"))
                .andReturn().getResponse().getContentAsString();
        // 방금 만든 일정의 번호예요. 아래에서 고치고 지울 때 주소에 써요.
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();

        // 끝나는 시각 없이도 만들 수 있다
        // endTime 을 빈 글자로 보내면 응답에서는 null(비어 있음)이어야 해요.
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"09:00\",\"endTime\":\"\",\"title\":\"회의\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.endTime").value(Matchers.nullValue()));

        // 한 달 치를 읽으면 시작 시각 순서로 나온다
        // 14시 일정을 먼저 만들었지만 목록에서는 9시 "회의"가 먼저 나와요.
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.schedules.length()").value(2))
                .andExpect(jsonPath("$.schedules[0].title").value("회의"))
                .andExpect(jsonPath("$.schedules[1].title").value("치과"));

        // 고칠 때는 받은 판 번호(처음 0)와 "나만 보기"를 같이 보낸다. 고치면 판 번호가 1 늘어난다
        // (문법) 문자열 두 덩이를 + 로 이으면 한 문장이 돼요. 줄이 길어서 나눠 적은 거예요.
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-10\",\"startTime\":\"10:00\",\"title\":\"치과 (바꿈)\","
                                + "\"privateToMe\":false,\"revision\":0}"))
                // 고치기는 200 이고, 날짜와 시작 시각이 바뀌고 끝 시각이 비며 판 번호가 1 이 돼야 해요.
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-12-10"))
                .andExpect(jsonPath("$.endTime").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.revision").value(1));

        // 지울 때도 지금 판 번호(고쳐서 1이 됐어요)를 같이 보내요. 204 가 돌아와야 해요.
        mvc.perform(delete("/api/schedules/" + id).param("revision", "1").session(session).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        // 지우고 나면 "회의" 하나만 남아요.
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.schedules.length()").value(1));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 잘못 적은 일정은 이유를 알려 주며 400
    // ------------------------------------------------------------------------------
    // [지키는 약속] 시작 시각 없음, 25:00 이나 24:00 같은 없는 시각, 시작과 같은 끝 시각, 이상한 날짜,
    //   빈 제목, 50자를 넘는 제목은 모두 400 이고 안내 문장도 정해진 것이 와요.
    // [왜 이 테스트가 있나요] 잘못된 값이 저장되면 일정이 엉뚱한 시각에 잡혀요. 안내 문장도
    //   화면에 그대로 보이니, 문장이 바뀌면 사용자가 보는 글이 달라져요.
    // [따라가 보기] 1) 회원을 만듦 2) 아래 표의 사례를 한 줄씩 서버에 보냄 3) 줄마다 400 과 문장을 확인
    @Test
    void rejectsBadSchedules() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-sched-bad@example.com", "검사", "STUDENT", "SOLO");
        // (문법) String[][] 는 "글자 두 개짜리 묶음들의 목록"이에요. 묶음마다 [보낼 JSON, 기대하는 안내 문장]이에요.
        String[][] cases = {
                { "{\"date\":\"2026-12-09\",\"startTime\":\"\",\"title\":\"a\"}", "시작 시각을 입력해 주세요." },
                { "{\"date\":\"2026-12-09\",\"startTime\":\"25:00\",\"title\":\"a\"}",
                        "시작 시각이 올바르지 않습니다. (00:00 ~ 23:59)" },
                // Codex 7번: 24:00 이 그날 00:00 으로 저장됐다
                { "{\"date\":\"2026-12-09\",\"startTime\":\"24:00\",\"title\":\"a\"}",
                        "시작 시각이 올바르지 않습니다. (00:00 ~ 23:59)" },
                // "9:30" 처럼 두 자리가 아닌 시각도 받지 않아요. (09:30 으로 적어야 해요)
                { "{\"date\":\"2026-12-09\",\"startTime\":\"9:30\",\"title\":\"a\"}",
                        "시작 시각이 올바르지 않습니다. (00:00 ~ 23:59)" },
                // 끝나는 시각도 같은 규칙이에요. 시작과 똑같은 시각도 막혀요.
                { "{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"endTime\":\"24:00\",\"title\":\"a\"}",
                        "끝나는 시각이 올바르지 않습니다. (00:00 ~ 23:59)" },
                { "{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"endTime\":\"10:00\",\"title\":\"a\"}",
                        "끝나는 시각은 시작 시각과 달라야 합니다." },
                // 연도가 너무 큰 날짜(+10000년)와 모양이 다른 날짜(12/09)는 날짜 오류예요.
                { "{\"date\":\"+10000-01-01\",\"startTime\":\"10:00\",\"title\":\"a\"}", "날짜가 올바르지 않습니다." },
                // 빈칸만 있는 제목은 비어 있는 것과 같아요.
                { "{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"title\":\"   \"}", "일정 제목을 입력해 주세요." },
                { "{\"date\":\"12/09\",\"startTime\":\"10:00\",\"title\":\"a\"}", "날짜가 올바르지 않습니다." },
                // "가".repeat(51) 은 "가"를 51번 이어 붙인 글자예요. 제목은 50자까지만 돼요.
                { "{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"title\":\"" + "가".repeat(51) + "\"}",
                        "일정 제목은 50자 이하여야 합니다." },
        };
        // (문법) for (String[] c : cases) 는 "사례를 하나씩 꺼내 c 라고 부르며 반복"이에요.
        // c[0] 은 보낼 JSON, c[1] 은 기대하는 안내 문장이에요.
        for (String[] c : cases) {
            mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON).content(c[0]))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(c[1]));
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 하루의 끝자락 시각과 긴 제목의 글자 수
    // ------------------------------------------------------------------------------
    // [지키는 약속] 00:00 ~ 23:59 는 그대로 저장돼요. 제목 글자 수는 사람이 보는 글자 기준이라
    //   이모지 하나도 한 글자로 세고, 51자면 막혀요.
    // [왜 이 테스트가 있나요] 하루의 경계 시각이 틀어지거나, 이모지가 두 글자로 세어져서 짧은 제목이
    //   막히는 실수를 잡아요.
    // [따라가 보기] 1) 00:00~23:59 일정 저장 2) 한글 26자 + 이모지 25개(합 51자)는 400
    @Test
    void edgesOfTheDayAndLongTitlesCountedByLetters() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-edge@example.com", "경계", "STUDENT", "SOLO");
        // 하루의 가장 이른 시각과 가장 늦은 시각도 받아요.
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"00:00\",\"endTime\":\"23:59\",\"title\":\"하루 종일\"}"))
                // 만들기는 201 이고, 시작과 끝 시각이 보낸 그대로 돌아와야 해요.
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startTime").value("00:00"))
                .andExpect(jsonPath("$.endTime").value("23:59"));
        // Codex 16번: 제목 글자 수는 사람이 보는 글자로 센다 (이모지 하나 = 한 글자). 51자는 막힌다.
        // (이모지가 섞인 50자가 저장되는지는 MySQL 에서 확인했다. 테스트용 H2 는 VARCHAR 길이를 이모지 하나에 2로 세어서 여기서는 못 본다)
        // 한글 26자 + 이모지 25개 = 51자예요. 자바가 센 길이로는 76이어도 사람 눈에는 51자라서 400 이에요.
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"09:00\",\"title\":\""
                                + "가".repeat(26) + "😀".repeat(25) + "\"}"))
                // 51자는 너무 길어서 400 과 정해진 안내 문장이 와야 해요.
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("일정 제목은 50자 이하여야 합니다."));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 일정마다 "나만 보기"를 고를 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 21번: 일정마다 "나만 보기"를 고를 수 있다. 보내지 않으면 팀원에게 공유하는 일정이다.
    //   다만 고칠 때 "나만 보기" 칸을 빼고 보내면 400 이고, 값은 그대로예요.
    // [왜 이 테스트가 있나요] 숨겨 둔 일정이 고치다가 실수로 팀원에게 공개되면 안 돼요.
    //   (독립 리뷰 E1: 예전에는 공유로 돌아갔다)
    // [따라가 보기] 1) 나만 보기로 생성 2) 칸을 빼고 고침 -> 400, 값 그대로 3) false 로 고침 -> 공유
    //   4) 만들 때 칸을 빼면 공유
    @Test
    void privateToMeRoundTrip() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-private@example.com", "비공개", "STUDENT", "TEAM");

        // 나만 보기(privateToMe: true)로 만들어요. 응답에도 true 로 돌아와야 해요.
        String created = mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-16\",\"startTime\":\"10:00\",\"title\":\"병원\",\"privateToMe\":true}"))
                // 만들기는 201 이고, 응답의 나만 보기 칸이 true 여야 해요.
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.privateToMe").value(true))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();
        // 달 목록에서 다시 읽어도 나만 보기가 켜져 있어요.
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.schedules[0].title").value("병원"))
                .andExpect(jsonPath("$.schedules[0].privateToMe").value(true));

        // 고칠 때 privateToMe 를 빼고 보내면 공유로 보지 않고 400 이다 (독립 리뷰 E1: 예전에는 공유로 돌아갔다)
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-16\",\"startTime\":\"10:00\",\"title\":\"병원\",\"revision\":0}"))
                .andExpect(status().isBadRequest());
        // 400 으로 돌려보냈으니 저장된 값은 그대로 나만 보기예요.
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andExpect(jsonPath("$.schedules[0].privateToMe").value(true));
        // 끄겠다고 분명히 보내면 공유로 바뀐다
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-16\",\"startTime\":\"10:00\",\"title\":\"병원\","
                                + "\"privateToMe\":false,\"revision\":0}"))
                // 고치기는 200 이고, 나만 보기가 꺼져서 응답에도 false 로 돌아와요.
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.privateToMe").value(false));
        // 만들 때는 빼고 보내면 공유다
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-17\",\"startTime\":\"10:00\",\"title\":\"공유\"}"))
                .andExpect(jsonPath("$.privateToMe").value(false));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 알림은 정해 둔 값만 고를 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 알림(몇 분 전에 알려 줄지)은 5, 10, 30, 60, 1440 분 중 하나이거나 비워야 해요.
    //   고칠 때 칸을 빼고 보내면 알림이 꺼져요.
    // [왜 이 테스트가 있나요] 엉뚱한 값(예: 100000분)이 저장되면 알림 시각이 이상해져요.
    // [따라가 보기] 1) 정해지지 않은 값 4개는 400 2) 1440(하루 전)으로 만들면 201
    //   3) 목록에서도 1440 4) 칸을 빼고 고치면 null(알림 꺼짐)
    @Test
    void reminderChoices() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-remind@example.com", "알림", "STUDENT", "SOLO");

        // 정해 둔 값(5, 10, 30, 60, 1440)이 아니면 400
        for (String bad : new String[] { "0", "7", "-10", "100000" }) {
            mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"date\":\"2026-12-09\",\"startTime\":\"10:00\",\"title\":\"a\",\"remindMinutes\":" + bad + "}"))
                    // 정해지지 않은 값이므로 400 과 정해진 안내 문장이 와야 해요.
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("알림 시각을 다시 골라 주세요."));
        }

        // 날짜를 2031년으로 멀리 잡은 것은, 알릴 시각이 이미 지난 일정은 서버가 막기 때문이에요.
        // 1440분 전(하루 전)으로 알림을 정해 만들어요.
        String created = mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2031-12-09\",\"startTime\":\"10:00\",\"title\":\"발표\",\"remindMinutes\":1440}"))
                // 만들기가 잘 됐으면 201 이고, 응답에도 알림 1440 이 들어 있어야 해요.
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.remindMinutes").value(1440))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();

        // 목록에서 다시 읽어도 알림이 1440 분으로 남아 있어요.
        mvc.perform(get("/api/calendar").param("month", "2031-12").session(session))
                .andExpect(jsonPath("$.schedules[0].remindMinutes").value(1440));

        // 고칠 때 remindMinutes 를 빼고 보내면 알림이 꺼진다
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2031-12-09\",\"startTime\":\"10:00\",\"title\":\"발표\","
                                + "\"privateToMe\":false,\"revision\":0}"))
                // 고치기가 잘 됐으면 200 이고, 알림 칸은 null(비어 있음)이 되어야 해요.
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remindMinutes").value(Matchers.nullValue()));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 밤을 넘기는 일정도 만들 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 끝나는 시각이 시작보다 이르면(22:00 ~ 07:00) 다음 날에 끝나는 일정으로 받아요.
    // [왜 이 테스트가 있나요] 야간 근무 같은 일정이 "끝이 더 이르다"는 이유로 막히면 안 돼요.
    // [따라가 보기] 1) 22:00 ~ 07:00 일정을 보냄 2) 201 과 같은 시각이 돌아옴
    @Test
    void overnightScheduleIsAllowed() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-night@example.com", "야간", "SHIFT_WORKER", "SOLO");

        // 끝나는 시각이 시작보다 이르면 다음 날에 끝나는 일정이다
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-09\",\"startTime\":\"22:00\",\"endTime\":\"07:00\",\"title\":\"나이트 근무\"}"))
                // 응답 번호는 201 이고, 시작과 끝 시각이 보낸 그대로 돌아와야 해요.
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.startTime").value("22:00"))
                .andExpect(jsonPath("$.endTime").value("07:00"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 범위를 벗어난 연도는 400
    // ------------------------------------------------------------------------------
    // [지키는 약속] 3000년이나 10000년 같은 연도는 달 보기와 라벨 떼기에서 400 이에요.
    //   (서버가 받는 연도는 1900 ~ 2999 년이에요. DateTexts 의 isUsableYear 에 있어요)
    // [왜 이 테스트가 있나요] 너무 큰 연도가 DB 나 날짜 계산에 들어가면 고장(500)이 날 수 있어요.
    // [따라가 보기] 1) 3000-01 로 달 보기 -> 400 2) +10000-01-01 날짜의 라벨 떼기 -> 400
    @Test
    void rejectsYearsOutOfRange() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-year@example.com", "연도", "STUDENT", "SOLO");

        // 3000년 1월은 서버가 받는 연도(1900 ~ 2999년)를 넘어서 400 이어야 해요.
        mvc.perform(get("/api/calendar").param("month", "3000-01").session(session))
                .andExpect(status().isBadRequest());
        // +10000-01-01 은 연도가 10000년이라 범위를 벗어나요. 라벨 떼기 요청도 400 이어야 해요.
        mvc.perform(delete("/api/day-labels/+10000-01-01").session(session).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 남의 일정은 고치거나 지울 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 다른 회원의 일정을 고치거나 지우려 하면 404(그런 것이 없어요)가 돌아와요.
    //   남의 일정은 내 목록에도 보이지 않아요.
    // [왜 이 테스트가 있나요] 일정 번호만 알면 남의 일정을 건드릴 수 있는 큰 구멍을 막아요.
    //   403 이 아니라 404 인 것은 "그런 일정이 있다"는 사실도 알려 주지 않으려는 거예요.
    // [따라가 보기] 1) 주인이 일정을 만듦 2) 남이 그 번호로 고침, 지움 -> 둘 다 404
    //   3) 남의 목록은 비어 있고 주인의 목록에는 그대로 있음
    @Test
    void cannotTouchSomeoneElsesSchedule() throws Exception {
        // 회원 두 명이에요. owner(주인)와 other(남)이고, 세션이 각자의 번호표예요.
        MockHttpSession owner = TestAccounts.surveyed(mvc, "cal-s-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "cal-s-other@example.com", "남", "STUDENT", "SOLO");

        // 먼저 주인이 일정을 하나 만들어 두고, 그 일정의 번호(id)를 꺼내요.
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
        // 지우기도 같아요. 위와 같은 방식으로 남의 번호표(other)로 보내요.
        mvc.perform(delete("/api/schedules/" + id).param("revision", "0").session(other).header(HEADER, "fetch"))
                .andExpect(status().isNotFound());
        // 남의 목록에는 일정이 없고, 주인의 목록에는 "비밀"이 그대로 있어요.
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(other))
                .andExpect(jsonPath("$.schedules.length()").value(0));
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(owner))
                .andExpect(jsonPath("$.schedules[0].title").value("비밀"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 라벨을 붙이는 일과 지우는 일이 동시에 와도 깨진 줄이 남지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 날짜에 라벨을 붙이는 요청과 그 라벨을 설정에서 지우는 요청이 거의 같은 순간에 와도,
    //   끝나고 나면 지워진 라벨을 가리키는 날짜 줄은 없어요.
    // [왜 이 테스트가 있나요] Codex 8번: 날짜에 라벨을 붙이는 요청이 "내 라벨이 맞다"고 확인한 뒤 저장하기 전에
    //   설정에서 그 라벨이 지워지면, 지워진 라벨을 가리키는 날짜 줄이 남았다. 두 일 모두 회원 줄을 먼저
    //   잠그므로 차례로 처리되어야 한다. (회원 줄을 잠근다는 것은 한 회원의 일을 한 번에 하나씩만
    //   하도록 줄을 세우는 거예요)
    // [따라가 보기] 1) 라벨을 새로 만듦 2) 붙이기와 지우기를 동시에 출발시킴
    //   3) 라벨이 사라졌는지, 그 날짜에 줄이 없는지 확인 4) 이것을 40번 되풀이
    @Test
    void labelDeletedWhileBeingPutOnADateLeavesNoBrokenRow() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-race@example.com", "경합", "STUDENT", "SOLO");
        // 서버 안의 주방을 직접 부르려면 회원 번호가 필요해요. /api/auth/me(내 정보)에서 꺼내요.
        String me = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        long userId = ((Number) JsonPath.read(me, "$.id")).longValue();

        // 한 번만 해서는 우연히 통과할 수 있어서 40번 되풀이해요. round 는 몇 번째 반복인지예요.
        for (int round = 0; round < 40; round++) {
            // 반복마다 이름이 다른 임시 라벨을 하나 만들고, 창고에서 그 라벨의 번호를 찾아요.
            String name = "임시" + round;
            labelService.create(userId, name, "gray");
            // (문법) .stream().filter(...).map(...).findFirst() 는 목록을 하나씩 흘려보내
            // "이름이 같은 것"만 남기고, 그 번호만 꺼내 첫 번째를 고르는 거예요. orElseThrow() 는 없으면 실패예요.
            long labelId = labelRepository.findByUserIdOrderBySortOrderAsc(userId).stream()
                    .filter(label -> label.getName().equals(name)).map(Label::getId).findFirst().orElseThrow();
            // 반복마다 다른 날짜(2032년 1월 1일부터 하루씩 뒤로)를 써서 서로 영향을 주지 않게 해요.
            LocalDate date = LocalDate.of(2032, 1, 1).plusDays(round);

            // 두 일을 동시에 출발시켜요. (-> 는 이름 없이 짧게 쓴 메서드(람다)예요)
            // 하나는 날짜에 라벨 붙이기, 다른 하나는 그 라벨 지우기예요. Together 가 같은 순간에 출발시켜요.
            // 한쪽이 규칙에 걸려 막혀도 실패로 치지 않고, 결과만 확인해요.
            Together.run(List.of(
                    () -> calendarService.setDayLabel(userId, date, labelId),
                    () -> {
                        labelService.delete(userId, labelId);
                        return null;
                    }));

            // 라벨은 지워졌다. 그 날짜에 줄이 남아 있다면 지워진 라벨을 가리키는 것이므로 없어야 한다
            // assertThat(...).isEmpty() 는 "비어 있어야 한다"는 확인이에요.
            assertThat(labelRepository.findById(labelId)).isEmpty();
            Optional<DayLabel> row = dayLabelRepository.findByUserIdAndLabelDate(userId, date);
            assertThat(row).isEmpty();
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 쓰기 요청은 머리말과 로그인이 있어야 한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] "화면이 보낸 요청"이라는 머리말(X-Requested-With) 없이 지우려 하면 403,
    //   로그인하지 않고 캘린더를 부르면 401 이에요.
    // [왜 이 테스트가 있나요] 문지기가 빠지면 아무나 남의 캘린더를 읽거나, 다른 사이트에서 몰래 보낸
    //   요청으로 데이터를 바꿀 수 있어요.
    // [따라가 보기] 1) 로그인은 했지만 머리말 없이 DELETE -> 403
    //   2) 번호표(세션) 없이 GET -> 401
    @Test
    void writeRequestsNeedHeaderAndLogin() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cal-guard@example.com", "문지기", "STUDENT", "SOLO");

        // 번호표는 있는데 .header(HEADER, "fetch") 를 일부러 뺐어요. 403(허용되지 않는 요청이에요)이 와야 해요.
        mvc.perform(delete("/api/day-labels/2026-12-09").session(session))
                .andExpect(status().isForbidden());
        // 번호표(.session)를 일부러 뺐어요. 401(로그인이 필요해요)이 와야 해요.
        mvc.perform(get("/api/calendar").param("month", "2026-12"))
                .andExpect(status().isUnauthorized());
    }


    @Test
    void accountSummaryOnlyCountsMyActiveSchedulesAcrossMonths() throws Exception {
        String url = "/api/calendar/account-summary";
        String header = "X-Planner-User";
        MockHttpSession me = TestAccounts.surveyed(mvc, "summary-own@example.com", "본인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "summary-other@example.com", "타인", "STUDENT", "SOLO");
        Object id = me.getAttribute(com.planner.auth.LoginSession.USER_ID);
        Object otherId = other.getAttribute(com.planner.auth.LoginSession.USER_ID);
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).session(me)).andExpect(status().isConflict());
        mvc.perform(get(url).session(me).header(header, otherId)).andExpect(status().isConflict());
        for (String date : List.of("2026-12-09", "2027-01-06", "2027-01-20")) {
            var response = mvc.perform(post("/api/schedules").session(me).header(HEADER, "fetch")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {"date":"%s","startTime":"11:00","title":"개인 일정","privateToMe":true}
                            """.formatted(date))).andExpect(status().isCreated()).andReturn();
            if (date.equals("2027-01-20")) {
                Object scheduleId = JsonPath.read(response.getResponse().getContentAsString(), "$.id");
                mvc.perform(delete("/api/schedules/" + scheduleId).param("revision", "0").session(me).header(HEADER, "fetch"))
                        .andExpect(status().isNoContent());
            }
        }
        mvc.perform(get(url).session(other).header(header, otherId).param("userId", id.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.activeCount").value(0));
        mvc.perform(get(url).session(me).header(header, id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.activeCount").value(2)).andExpect(jsonPath("$.googleLinked").value(false))
                .andExpect(jsonPath("$.*", Matchers.hasSize(2)))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", "no-store"));
    }
}
