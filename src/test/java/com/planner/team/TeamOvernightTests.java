// ====================================================================================
// 이 파일 한눈에 보기: TeamOvernightTests.java
// ====================================================================================
// [한마디로]
// 팀 캘린더가 "밤을 넘기는 일정"을 달 경계에서 제대로 보여 주는지 점검하는 테스트예요.
// 식당으로 치면, 어젯밤에 시작해서 오늘 새벽에 끝나는 야간 근무표가 오늘 장부에도 올라오는지
// 가짜 손님으로 미리 확인하는 거예요.
//
// [왜 필요한가요]
// 간호사처럼 밤 10시에 시작해 다음 날 아침 7시에 끝나는 일정이 있어요. 지난달 마지막 날 밤에
// 시작한 일정이 이달 1일 새벽까지 이어지는데, 그 달 치에서 빠지면 1일 새벽 근무가 비어 보여요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 지난달 마지막 날 밤에 시작해 이달 1일 새벽까지 이어지는 일정은 이달 치에도 같이 온다
// - 자정을 넘지 않는 일정, 0시에 끝나는 일정, 이틀 전에 시작한 일정은 이달 치에 오지 않는다
// - 지난달 치는 예전과 같이 지난달 일정만 온다
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → 서버의 TeamController(calendar 메서드) → TeamService(teamMonth 메서드).
// 일정을 저장하는 요청은 calendar 폴더의 일정 컨트롤러가 받아요.
//
// [이 파일에 나오는 낯선 말]
// - 팀 캘린더: 팀원들의 일정을 한 달 치씩 모아 보여 주는 화면이에요.
// - JsonPath: JSON 글자에서 원하는 값을 꺼내는 도구예요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.team 폴더(패키지)에 있어요. 팀 기능의 코드와 그 테스트를 모아 둔 곳이에요.
package com.planner.team;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요. 낯선 것만 풀어요.
// - HEADER: 문지기를 통과하려고 요청에 붙이는 표시의 이름 (TestAccounts 에 있어요)
// - get, post, status: 가짜 요청을 만들고 응답의 상태 코드를 확인하는 도구들
// - assertThat: "결과가 이래야 한다"고 확인하는 도구
// - JsonPath: JSON 글자에서 원하는 값을 꺼내는 도구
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

// [이 클래스]
// 팀 캘린더도 개인 캘린더(OvernightMonthTests)와 같이, 지난달 마지막 날 밤에 시작해서 이달 1일
// 새벽까지 이어지는 일정을 그 달 치에 같이 보낸다 (독립 리뷰 E6). 화면은 1일에
// "(전날부터) ~ 07:00"으로 그린다.
// 지난달 마지막 날의 다른 일정(자정을 넘지 않는 것, 0시에 끝나는 것)은 오지 않는다.
//
// @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요. 테스트가 끝나면 사라져요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class TeamOvernightTests {

    // 가짜 요청을 보내는 도구예요. 스프링이 알아서 넣어 줘요(@Autowired = "필요한 것을 넣어 달라").
    @Autowired
    private MockMvc mvc;

    // 도우미: 로그인한 사람의 일정 하나를 저장해요. 날짜, 시작·끝 시각, 제목을 받아요.
    // 저장이 201(새로 만들었어요)로 끝나지 않으면 여기서 테스트가 실패해요.
    // (문법) throws Exception 은 "문제가 생기면 예외를 밖으로 던진다"는 뜻이에요.
    private void add(MockHttpSession session, String date, String start, String end, String title) throws Exception {
        // POST /api/schedules 로 일정 JSON 을 보내요. .session(session)은 "이 번호표를 든 사람이 보낸다",
        // .header(...)는 문지기를 통과하는 표시, .contentType 은 "보내는 내용은 JSON"이에요.
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        // 요청에 실을 JSON 글자예요. 날짜, 시작, 끝, 제목을 이름과 값으로 짝지어 적어요.
                        .content("{\"date\":\"" + date + "\",\"startTime\":\"" + start + "\",\"endTime\":\"" + end
                                + "\",\"title\":\"" + title + "\"}"))
                // andExpect 는 "결과가 이래야 한다"고 확인하는 줄이에요. isCreated 는 201 이에요.
                .andExpect(status().isCreated());
    }

    // 도우미: 팀 달력 한 달 치에서 한 팀원의 일정을 "날짜 시작~끝 제목" 글자 목록으로 바꿔 돌려줘요.
    // 받는 것: viewer = 달력을 보는 사람, month = "2026-12" 같은 달, nickname = 볼 팀원의 닉네임
    private List<String> teamMonthOf(MockHttpSession viewer, String month, String nickname) throws Exception {
        // 팀 달력을 GET /api/teams/calendar?month=... 로 물어봐요. 200(잘 됐어요)이어야 해요.
        // 응답 내용은 글자(JSON)로 받아 둬요.
        String body = mvc.perform(get("/api/teams/calendar").param("month", month).session(viewer))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        // JSON 에서 닉네임이 맞는 팀원을 골라 그 사람의 일정들(schedules)만 꺼내요.
        // $.members[?(@.nickname == '...')] 는 "members 목록 중 닉네임이 같은 사람"이라는 검색식이에요.
        List<Map<String, Object>> schedules = JsonPath.read(body,
                "$.members[?(@.nickname == '" + nickname + "')].schedules[*]");
        // 일정 하나하나를 "2026-11-30 22:00~07:00 나이트" 같은 글자로 바꿔요.
        // (문법) stream/map/toList 는 목록을 하나씩 흘려보내며 바꾸는 도구이고, s -> ... 는 이름 없는
        // 짧은 메서드(람다)예요.
        return schedules.stream()
                .map(s -> s.get("date") + " " + s.get("startTime") + "~" + s.get("endTime") + " " + s.get("title"))
                .toList();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 지난달 마지막 날 밤의 일정이 이달 팀 캘린더에 같이 온다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 12월 팀 달력에는 11월 30일 밤 10시에 시작해 12월 1일 아침 7시에 끝나는 일정이
    //   같이 와요. 자정을 넘지 않는 일정, 0시에 끝나는 일정, 이틀 전에 시작한 일정은 오지 않아요.
    //   11월 달력은 예전과 같이 11월 일정만 와요.
    // [왜 이 테스트가 있나요] 이 약속이 없으면 12월 1일 새벽 근무가 팀 달력에서 비어 보이거나,
    //   상관없는 11월 일정이 12월에 섞여 들어와요.
    // [따라가 보기] 1) 간호사가 팀을 만들고 친구가 초대 코드로 들어가요. 2) 간호사가 일정 5개를
    //   저장해요. 3) 친구가 12월과 11월 팀 달력을 보고 간호사의 일정을 확인해요.
    @Test
    void lastNightOfThePreviousMonthComesWithTheTeamMonth() throws Exception {
        // 준비. 간호사와 친구를 가입·로그인·설문까지 마친 상태로 만들어요.
        // 맨 뒤 "TEAM" 은 설문에서 고른 "팀으로 쓰기"예요.
        MockHttpSession nurse = TestAccounts.surveyed(mvc, "team-night-a@example.com", "간호사", "SHIFT_WORKER", "TEAM");
        MockHttpSession friend = TestAccounts.surveyed(mvc, "team-night-b@example.com", "친구", "STUDENT", "TEAM");
        // 간호사가 팀을 만들고 응답에서 초대 코드를 꺼내요. 201 이어야 해요.
        String body = mvc.perform(post("/api/teams").session(nurse).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"밤샘 팀\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        // 응답 JSON 에서 team 안의 inviteCode(초대 코드)를 꺼내요.
        String code = JsonPath.read(body, "$.team.inviteCode");
        // 친구가 그 코드로 팀에 들어가요. 200(잘 됐어요)이어야 해요.
        mvc.perform(post("/api/teams/join").session(friend).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isOk());

        // 일정 다섯 개를 저장해요. 줄 끝 설명은 팀 달력에 오는지 안 오는지를 알려 줘요.
        // 11월 29일 22:00~07:00 은 이틀 전에 시작한 일정이라 12월에 오지 않아요.
        add(nurse, "2026-11-29", "22:00", "07:00", "그저께 밤");
        // 11월 30일 10:00~12:00 은 자정을 넘지 않아서 12월에 오지 않아요.
        add(nurse, "2026-11-30", "10:00", "12:00", "전날 낮");
        // 11월 30일 22:00~07:00 은 12월 1일 07:00 까지 이어지니 12월에도 와요.
        add(nurse, "2026-11-30", "22:00", "07:00", "나이트");
        // 11월 30일 23:00~00:00 은 0시에 끝나서 1일로 넘어가지 않아요. 12월에 오지 않아요.
        add(nurse, "2026-11-30", "23:00", "00:00", "자정에 끝");
        // 12월 1일 09:00~10:00 은 12월 일정이라 당연히 와요.
        add(nurse, "2026-12-01", "09:00", "10:00", "1일 회의");

        // 확인 1. 팀원(친구)이 보는 12월 팀 달력: 11월 30일 밤의 나이트가 같이 온다
        // containsExactly 는 "이 목록과 정확히 같은 내용, 같은 순서여야 한다"는 확인이에요.
        assertThat(teamMonthOf(friend, "2026-12", "간호사")).containsExactly(
                "2026-11-30 22:00~07:00 나이트",
                "2026-12-01 09:00~10:00 1일 회의");
        // 확인 2. 11월 치는 예전과 같다 (11월 것만). 11월 안의 일정 네 개가 날짜 순서로 와요.
        assertThat(teamMonthOf(friend, "2026-11", "간호사")).containsExactly(
                "2026-11-29 22:00~07:00 그저께 밤",
                "2026-11-30 10:00~12:00 전날 낮",
                "2026-11-30 22:00~07:00 나이트",
                "2026-11-30 23:00~00:00 자정에 끝");
    }

}
