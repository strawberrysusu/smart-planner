// ====================================================================================
// 이 파일 한눈에 보기: OvernightMonthTests.java
// ====================================================================================
// [한마디로]
// 밤을 넘기는 일정(예: 나이트 근무 22:00 ~ 07:00)이 달이 바뀌는 날에도 달력에 제대로 나오는지
// 확인하는 테스트예요. 식당으로 치면, 12월 31일 밤에 시작한 야간 근무가 1월 장부에도 적혀 있는지
// 가짜 손님으로 미리 점검하는 거예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 지난달 마지막 날 밤에 시작해서 이달 1일 새벽까지 이어지는 일정은 이달 목록에 같이 와요.
// - 자정(00:00)에 끝나거나 끝 시각이 없는 일정, 이틀 전에 시작한 일정은 따라오지 않아요.
// - 2월 말(평년과 윤년)과 해가 바뀌는 날도 같은 규칙이에요.
// - 다른 회원의 일정은 섞여 오지 않아요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [이 파일에 나오는 낯선 말]
// - 밤을 넘기는 일정: 끝나는 시각이 시작 시각보다 이른 일정이에요. 22:00 시작, 07:00 끝이면 다음 날 아침까지예요.
// - 201(isCreated): 새로 만들었다는 뜻의 응답 번호예요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - JsonPath: 응답 JSON 글자에서 원하는 값만 뽑아 주는 도구예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================
// 이 폴더(com.planner.calendar 의 테스트)는 캘린더 기능이 약속대로 움직이는지 점검하는 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - static import: 클래스 이름을 앞에 안 붙이고 get(...), status() 처럼 바로 쓰게 해 줘요.
// - HEADER: 서버가 "화면에서 온 요청"으로 알아보게 하는 요청 머리 이름이에요.
// - TestAccounts: 가입하고 로그인한 가짜 회원을 빠르게 만들어 주는 테스트용 도우미예요.
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

// 밤을 넘기는 일정(끝 시각이 시작보다 이름, 예: 나이트 근무 22:00 ~ 07:00)은 다음 날 새벽까지 이어진다 (독립 리뷰 E6).
// 예전에는 시작한 날에만 보여서, 다음 날을 열면 새벽에 일하는 중인데도 아무것도 없었다. 달이 바뀌는 날은 더 심했다:
// 11월 30일 밤에 시작한 근무는 12월 달력에 아예 오지 않았다.
// 이제 한 달 치를 읽으면 그 달의 일정에 더해, 지난달 마지막 날에 시작해서 이달 1일 새벽까지 이어지는 일정도 같이 온다
// (화면이 1일에 "(전날부터) ~ 07:00"을 그린다). 달 안의 다음 날은 화면이 같은 목록에서 찾아 그린다
// 이 규칙은 CalendarService 의 month 와 endsNextDay 가 지켜요.
// @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요. 테스트가 끝나면 사라져요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class OvernightMonthTests {

    // 스프링이 만들어 둔 가짜 요청 도구를 넣어 달라는 표시(@Autowired)와 그 도구예요.
    @Autowired
    private MockMvc mvc;

    // 도우미: 일정 하나를 저장하는 가짜 POST 요청("새로 만들어 주세요")을 보내요.
    // date = 날짜, start = 시작 시각, end = 끝 시각(없으면 null), title = 제목
    private void add(MockHttpSession session, String date, String start, String end, String title) throws Exception {
        // 끝 시각이 있을 때만 JSON 에 endTime 칸을 붙여요. 없으면 빈 글자예요.
        String endPart = end == null ? "" : ",\"endTime\":\"" + end + "\"";
        // perform = 가짜 요청 보내기. session = 그 사람으로 로그인한 상태로.
        // contentType 과 content 는 "보내는 내용이 JSON 이고, 내용은 이것"이라는 뜻이에요.
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"" + date + "\",\"startTime\":\"" + start + "\"" + endPart
                                + ",\"title\":\"" + title + "\"}"))
                // (문법) andExpect(status().isCreated()) 는 "응답 번호가 201 이어야 한다"는 확인이에요.
                .andExpect(status().isCreated());
    }

    // 도우미: 한 달 치 일정을 "날짜 시작~끝 제목" 글자 목록으로 돌려줘요.
    private List<String> monthOf(MockHttpSession session, String month) throws Exception {
        // 가짜 GET 요청("보여 주세요")을 /api/calendar?month=... 로 보내고, 200 인지 확인한 뒤 응답 글자를 받아요.
        String body = mvc.perform(get("/api/calendar").param("month", month).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        // JSON 에서 schedules 목록(일정들)을 꺼내요. 일정 하나는 이름과 값의 짝(Map)이에요.
        List<Map<String, Object>> schedules = JsonPath.read(body, "$.schedules");
        // (문법) .stream().map(...) 은 목록의 일정을 하나씩 글자 한 줄로 바꿔요. s -> ... 는 람다(이름 없는 짧은 메서드)예요.
        // 끝 시각이 없는 일정은 "null" 이라는 글자로 나와요.
        return schedules.stream()
                .map(s -> s.get("date") + " " + s.get("startTime") + "~" + s.get("endTime") + " " + s.get("title"))
                .toList();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 지난달 마지막 날 밤의 일정은 이달 달력에 같이 온다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 한 달 치를 읽으면 지난달 마지막 날에 시작해 이달 1일 새벽까지 이어지는 일정이 같이 와요.
    //   자정에 끝나거나 끝 시각이 없는 일정, 이틀 전에 시작한 일정은 오지 않아요 (CalendarService 의 month).
    // [왜 이 테스트가 있나요] 없으면 11월 30일 밤 근무가 12월 달력에서 사라지는 옛 실수를 놓쳐요.
    // [따라가 보기]
    //   1) 11월 29일부터 12월 31일까지 일정 일곱 개를 넣어요.
    //   2) 12월 치에는 "나이트"(11/30 22:00 ~ 07:00)가 들어오고, 29일 일정과 자정 끝 일정은 빠져요.
    //   3) 1월 치에는 12월 31일 밤 근무가 오고, 11월 치에는 11월 일정만 와요.
    @Test
    void lastNightOfThePreviousMonthComesWithTheMonth() throws Exception {
        // 준비. 가짜 회원을 만들고 로그인해요. 마지막 두 칸은 설문에서 고른 상황과 사용 방식이에요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "night-month@example.com", "야간", "SHIFT_WORKER", "SOLO");
        // 일정 일곱 개를 저장해요. 줄 끝에 있던 설명은 아래 줄마다 위로 옮겨 적었어요.
        // 11월 29일 22:00 ~ 07:00 은 30일 아침에 끝나요. 이틀 전에 시작한 일정이라 12월 1일까지 오지 않아요.
        add(session, "2026-11-29", "22:00", "07:00", "그저께 밤");
        // 자정을 넘지 않는 낮 일정이에요.
        add(session, "2026-11-30", "10:00", "12:00", "전날 낮");
        // 끝 시각이 없는 일정이에요. (문법) null 은 "비어 있음"이에요.
        add(session, "2026-11-30", "21:00", null, "끝 없음");
        // 12월 1일 07:00 까지 이어지는 일정이에요. 이것이 12월 치에 따라와야 해요.
        add(session, "2026-11-30", "22:00", "07:00", "나이트");
        // 0시에 끝나서 1일로 넘어가지 않아요.
        add(session, "2026-11-30", "23:00", "00:00", "자정에 끝");
        // 12월 안의 일정 둘이에요. 1일 회의는 평범한 일정이고, 해넘이 근무는 1월 1일 07:00 까지 이어져요.
        add(session, "2026-12-01", "09:00", "10:00", "1일 회의");
        add(session, "2026-12-31", "22:00", "07:00", "해넘이 근무");

        // 확인. (문법) containsExactly(...) 는 "이 목록과 순서까지 똑같아야 한다"는 확인이에요.
        // 12월 치: 11월 30일의 나이트 + 12월의 두 일정, 이 셋뿐이에요.
        assertThat(monthOf(session, "2026-12")).containsExactly(
                "2026-11-30 22:00~07:00 나이트",
                "2026-12-01 09:00~10:00 1일 회의",
                "2026-12-31 22:00~07:00 해넘이 근무");
        // 해가 바뀌어도 같다: 1월에는 12월 31일 밤의 일정이 온다
        assertThat(monthOf(session, "2027-01")).containsExactly("2026-12-31 22:00~07:00 해넘이 근무");
        // 11월 치는 예전과 같다 (10월 31일 밤에 시작한 일정이 없으니 11월 것만)
        assertThat(monthOf(session, "2026-11")).containsExactly(
                // 다섯 일정이 모두 11월 안이고, 자정에 끝난 것과 끝 없는 것도 그대로 있어요.
                "2026-11-29 22:00~07:00 그저께 밤",
                "2026-11-30 10:00~12:00 전날 낮",
                "2026-11-30 21:00~null 끝 없음",
                "2026-11-30 22:00~07:00 나이트",
                "2026-11-30 23:00~00:00 자정에 끝");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 2월 마지막 날 밤도 3월에 온다 (평년과 윤년)
    // ------------------------------------------------------------------------------
    // [지키는 약속] 2월의 마지막 날 밤 일정은 3월 치에 와요. 평년은 28일, 윤년은 29일이 마지막 날이에요.
    // [왜 이 테스트가 있나요] 없으면 "달의 마지막 날"을 31일이나 28일로 잘못 정하는 실수를 놓쳐요.
    // [따라가 보기]
    //   1) 2027년 2월 28일, 2028년 2월 28일과 29일 밤에 일정을 넣어요.
    //   2) 2027년 3월 치에는 2월 28일 일정이 와요.
    //   3) 2028년 3월 치에는 29일 일정만 오고, 28일 일정은 오지 않아요.
    @Test
    void shortAndLeapFebruaryNightsComeWithMarch() throws Exception {
        // 준비. 이 테스트용 가짜 회원을 만들어요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "night-feb@example.com", "이월", "SHIFT_WORKER", "SOLO");
        add(session, "2027-02-28", "22:00", "06:00", "2월 마지막 밤");
        // 2028년은 29일이 있어서 3월로 넘어가지 않는다
        add(session, "2028-02-28", "22:00", "06:00", "윤년 28일 밤");
        add(session, "2028-02-29", "23:30", "05:00", "윤년 29일 밤");

        // 확인. 두 해의 3월 치를 읽어서 마지막 날 밤 일정만 있는지 봐요.
        assertThat(monthOf(session, "2027-03")).containsExactly("2027-02-28 22:00~06:00 2월 마지막 밤");
        assertThat(monthOf(session, "2028-03")).containsExactly("2028-02-29 23:30~05:00 윤년 29일 밤");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 남의 밤 일정은 내 달력에 들어오지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 다른 회원이 지난달 마지막 날 밤에 넣은 일정은 내 달력에 오지 않아요.
    // [왜 이 테스트가 있나요] 없으면 달이 바뀌는 날 일정을 읽을 때 회원 구분이 빠져 남의 일정이 섞이는 실수를 놓쳐요.
    // [따라가 보기]
    //   1) 주인이 9월 30일 밤 일정을 넣어요. 2) 주인의 10월 치에는 그 일정이 와요.
    //   3) 다른 회원의 10월 치는 비어 있어요.
    @Test
    void someoneElsesNightDoesNotComeIn() throws Exception {
        // 준비. 가짜 회원 두 명(주인, 남)을 만들어요.
        MockHttpSession owner = TestAccounts.surveyed(mvc, "night-owner@example.com", "주인", "SHIFT_WORKER", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "night-other@example.com", "남", "SHIFT_WORKER", "SOLO");
        // 주인만 일정을 넣어요.
        add(owner, "2026-09-30", "22:00", "07:00", "주인의 밤");

        // 확인. 주인은 일정을 받고, 남은 빈 목록(isEmpty)을 받아야 해요.
        assertThat(monthOf(owner, "2026-10")).containsExactly("2026-09-30 22:00~07:00 주인의 밤");
        assertThat(monthOf(other, "2026-10")).isEmpty();
    }

    @Test
    void implicitOvernightEndMustStayWithinSupportedYears() throws Exception {
        var session = TestAccounts.surveyed(mvc, "night-limit@example.com", "연말", "SHIFT_WORKER", "SOLO");
        add(session, "2999-12-30", "22:00", "07:00", "마지막 야간");
        add(session, "2999-12-31", "22:00", "23:00", "당일 종료");
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"date":"2999-12-31","startTime":"22:00","endTime":"07:00","title":"연도 초과"}
                                """))
                .andExpect(status().isBadRequest());
    }
}
