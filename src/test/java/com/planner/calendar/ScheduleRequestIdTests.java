// ====================================================================================
// 이 파일 한눈에 보기: ScheduleRequestIdTests.java
// ====================================================================================
// [한마디로]
// "일정 추가"를 실수로 두 번 보내도 일정이 하나만 생기는지 확인하는 테스트 묶음이에요.
// 식당으로 치면, 손님이 같은 주문서를 두 번 냈을 때 음식이 두 번 나오지 않는지
// 가짜 손님을 보내서 미리 점검하는 것과 같아요.
//
// [왜 필요한가요]
// 예전에 이런 일이 있었어요 (독립 리뷰 C3).
// - 화면에서 "일정 추가"를 눌렀는데 답을 받지 못했어요.
//   (20초 동안 멈춤, 연결이 끊김, 저장하는 중에 다른 메뉴로 감)
// - 화면에는 실패로 보이는데, 서버에는 이미 저장돼 있었어요.
// - 그래서 다시 누르면 같은 일정이 두 개 생겼어요.
// 지금은 이렇게 막아요.
// - 화면은 "일정 추가" 한 번마다 요청 번호(requestId)를 붙여요.
//   같은 내용을 다시 보낼 때는 같은 번호를 써요.
// - 서버는 같은 회원이 같은 번호로 다시 보내면 새로 만들지 않고, 먼저 만든 일정을 돌려줘요.
// 이 파일이 없으면, 누가 코드를 고치다가 이 약속을 깨뜨려도 아무도 모르고 지나가요.
//
// [사이트에서 언제 실행되나요]
// 이 파일은 사이트에서 실행되지 않아요. 개발하는 사람이 테스트를 돌릴 때만 실행돼요.
// 이 파일이 확인하는 서버 코드는 아래 두 곳에서 눌렀을 때 실행돼요.
// - 캘린더 화면의 "일정 추가" (frontend/src/CalendarPage.tsx)
// - 추천 화면의 "오늘 일정에 넣기" (frontend/src/RecommendPage.tsx)
// 두 화면 모두 POST /api/schedules 로 요청 번호를 같이 보내요.
// 요청 번호는 frontend/src/requestIds.ts 가 만들어요.
//
// [앞뒤로 이어지는 파일]
// 이 테스트 → (가짜 요청) → CalendarController 의 createSchedule
//   → CalendarService 의 createSchedule → ScheduleRepository → DB 의 schedules 표
// 이 테스트가 빌려 쓰는 도우미
// - TestAccounts: 가입하고 로그인하고 설문까지 마친 가짜 회원을 만들어 줘요.
// - Together: 여러 일을 거의 같은 순간에 시작시켜 줘요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// 1) 같은 요청 번호로 두 번 보내면, 두 번째는 먼저 만든 일정을 돌려받아요. 일정은 하나예요.
// 2) 요청 번호가 다르거나 아예 없으면, 보낼 때마다 새 일정이 생겨요.
// 3) 다른 회원이 우연히 같은 요청 번호를 보내도, 내 일정이 그 사람에게 가지 않아요.
// 4) 모양이 이상한 요청 번호(너무 긺, 한글, 빈칸, 빈 글자)는 400 으로 거절해요.
// 5) 같은 번호가 같은 순간에 열 번 와도 일정은 하나만 생겨요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [이 파일에 나오는 낯선 말]
// - 테스트: 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 사람이 매번 눌러 보지 않아도 돼요.
// - 요청(request): 브라우저가 서버에 보내는 "이거 해 주세요"예요.
// - 응답(response): 서버가 브라우저에 돌려주는 답이에요.
// - 요청 번호(requestId): 화면이 "일정 추가" 한 번마다 붙이는 무작위 글자예요.
//   서버가 "아까 받은 그 주문서구나"라고 알아보는 데 써요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 잘 됐는지 안 됐는지를 번호로 알려 줘요.
//   200 잘 됐어요 / 201 새로 만들었어요 / 400 보낸 내용이 잘못됐어요
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을 짝지어 적어요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - assertThat(...): "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패(빨간색)해요.
// - DB(데이터베이스): 데이터를 오래 보관하는 프로그램이에요. 서버를 껐다 켜도 내용이 남아요.
// - H2: 테스트할 때만 잠깐 쓰는 가벼운 DB 예요. 테스트가 끝나면 사라져요.
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요.
// - 스레드(thread): 프로그램 안에서 일을 하는 일꾼 한 명이에요. 여럿이면 여러 일을 같은 때에 해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/calendar 폴더에 속해요. 캘린더(날짜 라벨, 일정)에 관한 것을 모아 둔 곳이에요.
// 테스트 파일은 src/test 아래에, 확인받는 진짜 코드는 src/main 아래의 같은 이름 폴더에 있어요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// (문법) import static 은 "클래스 이름을 앞에 붙이지 않고 그 이름만으로 쓰겠다"는 뜻이에요.
// - HEADER: 요청에 붙이는 머리글의 이름 "X-Requested-With" 예요. TestAccounts 에 적혀 있어요.
// - assertThat: "결과가 이래야 한다"고 확인하는 도구
// - get, post: "보여 주세요"(GET), "새로 만들어 주세요"(POST) 종류의 가짜 요청을 만드는 도구
// - status: 응답의 상태 코드를 확인하는 도구 (가져오기만 하고, 이 파일에서는 쓰지 않아요)
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 자바에 처음부터 들어 있는 기본 도구들이에요.
// - LocalDate: "2031년 9월 1일" 같은 날짜를 담는 도구
// - LocalTime: "9시 0분" 같은 시각을 담는 도구
// - ArrayList, List: 여러 개를 순서대로 담는 목록
// - HashSet, Set: 같은 값은 한 번만 담는 모음. 똑같은 값을 또 넣어도 하나로 쳐요.
// - Callable: "나중에 실행할 일 하나"를 담는 상자
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;

// 테스트 도구(JUnit)와 스프링의 테스트용 도구들이에요.
// - Test: "이 메서드는 테스트"라는 이름표
// - Autowired: "이 칸에 맞는 객체를 스프링이 넣어 달라"는 이름표
// - AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표
// - SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표
// - AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표
// - MediaType: "보내는 내용이 JSON 이다" 같은 내용의 종류에 이름을 붙여 둔 목록
// - MockHttpSession: 테스트용 가짜 세션. 로그인한 사람의 번호표 노릇을 해요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구
// - MvcResult: 가짜 요청을 보낸 뒤 돌아온 결과(상태 코드, 내용)를 담은 상자
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

// 바깥 도구 하나와 우리 프로젝트의 클래스들이에요.
// - JsonPath: JSON 글자에서 원하는 칸의 값만 꺼내는 도구
// - ScheduleInput: 일정을 만들 때 주방(CalendarService)에 넘기는 값 묶음 (날짜, 시각, 제목 등)
// - TestAccounts: 가입하고 로그인한 가짜 회원을 빠르게 만들어 주는 테스트 도우미
// - Together: 여러 일을 거의 같은 순간에 시작시키는 테스트 도우미
import com.jayway.jsonpath.JsonPath;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

// ------------------------------------------------------------------------------------
// ScheduleRequestIdTests: "일정 추가"의 요청 번호 약속을 확인하는 테스트 클래스
// ------------------------------------------------------------------------------------
// 독립 리뷰 C3 에서 나온 문제를 막았는지 확인해요.
// - 문제: "일정 추가"의 답을 받지 못하면(20초 멈춤, 연결 끊김, 저장 중 다른 메뉴로 감)
//   화면은 실패로 보이는데 서버에는 저장돼 있어서, 다시 누르면 같은 일정이 두 개 생겼어요.
// - 지금: 화면은 "일정 추가" 한 번마다 요청 번호(requestId)를 붙이고,
//   같은 내용을 다시 보낼 때 같은 번호를 써요.
// - 서버는 같은 회원의 같은 번호면 새로 만들지 않고 먼저 만든 일정을 돌려줘요.
//
// 클래스 위의 이름표 세 개는 이런 뜻이에요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
//   식당으로 치면 직원(컨트롤러), 주방(서비스), 창고 담당(리포지토리)을 모두 출근시키는 거예요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
//   그래서 이 테스트를 아무리 돌려도 진짜 일정 장부는 바뀌지 않아요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ScheduleRequestIdTests {

    // 가짜 요청을 보내는 도구예요. 가짜 손님 노릇을 해요.
    // @Autowired 가 붙어 있어서 우리가 new 로 만들지 않아도 스프링이 이 칸에 넣어 줘요.
    @Autowired
    private MockMvc mvc;

    // 일정의 실제 규칙을 처리하는 주방(CalendarService)이에요.
    // 마지막 테스트가 가짜 요청을 거치지 않고 주방에 바로 일을 시킬 때 써요.
    @Autowired
    private CalendarService calendarService;

    // 일정 장부(schedules 표)를 꺼내 보는 창고 담당이에요.
    // 테스트가 끝에 "장부에 정말 한 줄만 있는지" 직접 세어 볼 때 써요.
    @Autowired
    private ScheduleRepository scheduleRepository;

    // ------------------------------------------------------------------------------
    // add: "일정 추가" 가짜 요청을 한 번 보내는 도우미
    // ------------------------------------------------------------------------------
    // [하는 일] 2031-09-01 10:00 "치과" 일정을 만들어 달라고 POST /api/schedules 로 보내요.
    // [언제 불리나요] 아래 테스트들이 일정을 넣어 볼 때마다 불러요. 같은 코드를 되풀이하지 않으려고 뽑았어요.
    // [받는 것] session = 누가 보내는지 알려 주는 번호표(로그인한 가짜 회원의 세션)
    //           requestId = 붙일 요청 번호 (예: "aaaa-1"). null 이면 요청 번호 칸을 아예 넣지 않아요.
    // [돌려주는 것] 서버가 돌려준 결과(상태 코드와 내용)를 담은 MvcResult
    // [예로 따라가 보기]
    //   requestId 가 "aaaa-1" 이면 보내는 내용은
    //   {"date":"2031-09-01","startTime":"10:00","title":"치과","requestId":"aaaa-1"} 이에요.
    //   requestId 가 null 이면 {"date":"2031-09-01","startTime":"10:00","title":"치과"} 이에요.
    // (문법) throws Exception 은 "이 안에서 문제가 생기면 부른 쪽으로 그대로 넘긴다"는 표시예요.
    //        테스트에서는 문제가 넘어오면 그 테스트가 실패로 표시돼요.
    private MvcResult add(MockHttpSession session, String requestId) throws Exception {
        // 요청 번호 칸에 들어갈 글자 조각을 만들어요.
        // (문법) 조건 ? 가 : 나 는 "조건이 맞으면 가, 아니면 나"예요.
        //        requestId 가 null(비어 있음)이면 빈 글자 "" 를, 아니면 ,"requestId":"번호" 를 만들어요.
        // (문법) 글자 안에 큰따옴표를 넣으려면 그 앞에 기울어진 막대 기호를 하나 붙여요.
        //        붙이지 않으면 자바가 "여기서 글자가 끝났다"고 잘못 알아들어요.
        String id = requestId == null ? "" : ",\"requestId\":\"" + requestId + "\"";
        // 가짜 요청을 만들어서 보내요. 점(.)으로 이어 붙인 것은 주문서의 칸을 하나씩 채우는 거예요.
        // - mvc.perform(...): 괄호 안의 가짜 요청을 서버에 보내요.
        // - post("/api/schedules"): 이 주소로 가는 POST("새로 만들어 주세요") 요청이에요.
        // - .session(session): 이 번호표를 든 사람이 보낸다고 알려요. 없으면 로그인하지 않은 사람이 돼요.
        // - .header(HEADER, "fetch"): "X-Requested-With" 라는 머리글을 붙여요.
        //   우리 화면이 보낸 요청이라는 표시예요. 이것이 없으면 문지기(CsrfHeaderInterceptor)가
        //   403(허용되지 않는 요청)으로 막아요.
        return mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        // 보내는 내용이 JSON 양식이라고 알려요.
                        .contentType(MediaType.APPLICATION_JSON)
                        // 실제로 보내는 내용이에요. 날짜, 시작 시각, 제목 뒤에 위에서 만든 조각을 붙여요.
                        .content("{\"date\":\"2031-09-01\",\"startTime\":\"10:00\",\"title\":\"치과\"" + id + "}"))
                // 돌아온 결과를 통째로 받아서 돌려줘요. 상태 코드는 부른 쪽이 꺼내서 확인해요.
                .andReturn();
    }

    // ------------------------------------------------------------------------------
    // userIdOf: 이 번호표(세션)의 주인이 몇 번 회원인지 알아내는 도우미
    // ------------------------------------------------------------------------------
    // [하는 일] "지금 로그인한 사람이 누구인지" 알려 주는 주소 GET /api/auth/me 에 물어봐요.
    //           돌아온 내용에서 회원 번호(id)만 꺼내요.
    // [언제 불리나요] 테스트가 장부에서 "이 회원의 일정 수"를 셀 때 회원 번호가 필요해서 불러요.
    // [받는 것] session = 로그인한 가짜 회원의 세션
    // [돌려주는 것] 회원 번호 (예: 1)
    private long userIdOf(MockHttpSession session) throws Exception {
        // GET /api/auth/me 를 보내고, 돌아온 응답의 내용을 글자로 받아요.
        // 내용은 {"id":1,"email":"...","nickname":"..."} 같은 JSON 이에요.
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        // JSON 에서 id 칸의 값만 꺼내요. "$.id" 에서 $ 는 JSON 전체, .id 는 그 안의 id 칸이에요.
        // (문법) (Number) 는 "꺼낸 값을 숫자로 다루겠다"는 표시예요.
        //        .longValue() 로 큰 정수(long)로 바꿔서 돌려줘요.
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // idOf: 서버가 돌려준 결과에서 일정 번호(id)를 꺼내는 도우미
    // ------------------------------------------------------------------------------
    // [하는 일] "일정 추가"의 응답 내용은 만든 일정의 JSON 이에요. 그 안의 id 칸을 꺼내요.
    // [언제 불리나요] 두 번 보낸 결과가 "같은 일정"인지 번호로 비교할 때 불러요.
    // [받는 것] result = add 가 돌려준 결과
    // [돌려주는 것] 일정 번호 (예: 12)
    // (문법) static 은 객체를 만들지 않고도 쓸 수 있다는 표시예요. 이 메서드는 위의 필드를 쓰지 않아요.
    private static long idOf(MvcResult result) throws Exception {
        // 응답 내용을 글자로 받아서 id 칸의 값을 꺼내고, 큰 정수로 바꿔요. (userIdOf 와 같은 방식)
        return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 요청을 다시 보내면 먼저 만든 일정을 돌려받는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 회원이 같은 요청 번호로 두 번 보내면
    //   - 첫 번째는 201(새로 만들었어요)
    //   - 두 번째는 200(잘 됐어요)이고, 내용은 첫 번째와 같은 일정
    //   - 장부에는 일정이 한 줄만 있어요.
    // [왜 이 테스트가 있나요] 이 파일의 중심이 되는 테스트예요.
    //   CalendarService 의 createSchedule 에서 "같은 번호로 먼저 만든 일정이 있는지 찾는" 부분을
    //   누가 실수로 지우면, 답을 못 받고 다시 누른 사람의 일정이 다시 두 개가 돼요.
    //   이 테스트가 그 실수를 빨간색으로 알려 줘요.
    //   CalendarController 가 201 과 200 을 가려서 답하는지도 함께 확인해요.
    // [따라가 보기]
    //   1) 가짜 회원을 만들고 회원 번호를 알아내요.
    //   2) 같은 요청 번호로 "일정 추가"를 두 번 보내요.
    //   3) 상태 코드, 일정 번호, 장부의 줄 수를 확인해요.
    @Test
    void theSameRequestSentAgainGivesBackTheFirstSchedule() throws Exception {
        // 준비 1. 가입, 로그인, 설문까지 마친 가짜 회원을 만들고 그 세션(번호표)을 받아요.
        //   차례로 이메일, 닉네임, 설문의 상황("STUDENT" = 학생), 쓰는 방식("SOLO" = 혼자 쓰기)이에요.
        //   이메일은 테스트마다 다르게 써요. 같은 이메일로는 두 번 가입할 수 없기 때문이에요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "reqid-again@example.com", "다시", "STUDENT", "SOLO");
        // 준비 2. 이 회원의 번호를 알아 둬요. 끝에서 장부를 셀 때 써요.
        long userId = userIdOf(session);
        // 준비 3. 요청 번호를 하나 정해요. 진짜 화면이 보내는 것과 같은 모양(36자)이에요.
        String requestId = "7d3c1b0e-5c1f-4f7e-9a63-2f1c7b9e0a11";

        // 실행. 같은 요청 번호로 두 번 보내요. 답을 못 받아 다시 누른 상황을 흉내 낸 거예요.
        MvcResult first = add(session, requestId);
        MvcResult again = add(session, requestId);

        // 확인 1. 첫 번째 응답의 상태 코드는 201(새로 만들었어요)이어야 해요.
        // (문법) assertThat(가).isEqualTo(나) 는 "가 와 나 가 같아야 한다"예요. 다르면 테스트가 실패해요.
        assertThat(first.getResponse().getStatus()).isEqualTo(201);
        // 확인 2. 두 번째는 200(잘 됐어요)이어야 해요. 새로 만들지 않고 먼저 것을 돌려줬다는 뜻이에요.
        assertThat(again.getResponse().getStatus()).isEqualTo(200);
        // 확인 3. 두 번째로 받은 일정의 번호가 첫 번째와 같아야 해요. 같은 일정이라는 증거예요.
        assertThat(idOf(again)).isEqualTo(idOf(first));
        // 확인 4. 장부를 직접 세어 봐요. 이 회원의 2031-09-01 일정은 1개여야 해요.
        //   응답만 믿지 않고 장부까지 보는 까닭은, 답은 맞게 주면서 몰래 두 줄을 넣는 실수도 잡으려는 거예요.
        assertThat(scheduleRepository.countByUserIdAndScheduleDate(userId, LocalDate.of(2031, 9, 1))).isEqualTo(1);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 요청 번호가 다르거나 없으면 보낼 때마다 새 일정이 생긴다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    //   - 요청 번호가 서로 다르면 내용이 똑같아도 따로따로 새 일정이에요.
    //   - 요청 번호를 아예 보내지 않으면 예전처럼 보낼 때마다 새 일정이에요.
    // [왜 이 테스트가 있나요] 겹침을 막다가 거꾸로 너무 많이 막는 실수를 잡아요.
    //   예를 들어 "날짜와 제목이 같으면 같은 일정"으로 잘못 고치면,
    //   같은 날 "치과"를 일부러 두 번 넣으려는 사람이 넣지 못하게 돼요.
    //   요청 번호가 없는 요청끼리 서로 같은 것으로 묶어 버리는 실수도 여기서 드러나요.
    // [따라가 보기]
    //   1) 가짜 회원을 만들어요.
    //   2) 번호 "aaaa-1", "aaaa-2", 번호 없음, 번호 없음으로 네 번 보내요.
    //   3) 네 번 모두 201 이고, 장부에 4줄이 있는지 확인해요.
    @Test
    void differentRequestsOrNoRequestIdMakeNewSchedules() throws Exception {
        // 준비. 가짜 회원을 만들고 회원 번호를 알아 둬요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "reqid-new@example.com", "새로", "STUDENT", "SOLO");
        long userId = userIdOf(session);

        // 실행과 확인을 한 줄에 같이 해요. 보내고, 돌아온 상태 코드가 201 인지 바로 봐요.
        // 요청 번호가 "aaaa-1" 과 "aaaa-2" 로 다르니까 둘 다 새로 만들어져야 해요.
        assertThat(add(session, "aaaa-1").getResponse().getStatus()).isEqualTo(201);
        assertThat(add(session, "aaaa-2").getResponse().getStatus()).isEqualTo(201);
        // 요청 번호를 보내지 않는 화면(예전 화면, 다른 도구)은 예전처럼 보낼 때마다 새로 만들어요.
        // null 을 넘기면 add 가 요청 번호 칸을 아예 넣지 않아요. 두 번 보내면 두 번 다 201 이어야 해요.
        assertThat(add(session, null).getResponse().getStatus()).isEqualTo(201);
        assertThat(add(session, null).getResponse().getStatus()).isEqualTo(201);
        // 장부를 세어 봐요. 네 번 모두 새로 만들었으니 그날 일정은 4개여야 해요.
        assertThat(scheduleRepository.countByUserIdAndScheduleDate(userId, LocalDate.of(2031, 9, 1))).isEqualTo(4);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 다른 사람이 같은 요청 번호를 보내면 그 사람의 일정이 따로 생긴다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 요청 번호는 회원마다 따로 세요.
    //   남이 나와 같은 번호를 보내도 내 일정이 그 사람에게 돌아가지 않아요.
    // [왜 이 테스트가 있나요] 서버는 "이 회원 번호 + 이 요청 번호"로 먼저 만든 일정을 찾아요
    //   (ScheduleRepository 의 findByUserIdAndRequestId).
    //   누가 이것을 요청 번호만으로 찾게 고치면, 남이 같은 번호를 보냈을 때
    //   내 일정의 내용이 그 사람 화면에 보이게 돼요. 남의 일정이 새어 나가는 큰 실수예요.
    //   이 테스트가 그것을 잡아요.
    // [따라가 보기]
    //   1) 가짜 회원 두 명("나", "남")을 만들어요.
    //   2) 둘이 똑같은 요청 번호 "same-number" 로 한 번씩 보내요.
    //   3) 둘 다 201 이고, 일정 번호가 서로 다르고, 두 번째 일정의 주인이 "남"인지 확인해요.
    @Test
    void anotherPersonsSameRequestIdIsTheirOwn() throws Exception {
        // 준비. 서로 다른 가짜 회원 두 명을 만들어요. 번호표(세션)도 따로 받아요.
        MockHttpSession mine = TestAccounts.surveyed(mvc, "reqid-mine@example.com", "나", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "reqid-other@example.com", "남", "STUDENT", "SOLO");

        // 실행. 두 사람이 똑같은 요청 번호로 한 번씩 보내요. a 는 내 결과, b 는 남의 결과예요.
        MvcResult a = add(mine, "same-number");
        MvcResult b = add(other, "same-number");

        // 확인 1. 둘 다 201(새로 만들었어요)이어야 해요.
        //   남의 요청이 200 이면 내 일정을 돌려받았다는 뜻이라 약속이 깨진 거예요.
        assertThat(a.getResponse().getStatus()).isEqualTo(201);
        assertThat(b.getResponse().getStatus()).isEqualTo(201);
        // 확인 2. 두 일정의 번호가 서로 달라야 해요. isNotEqualTo 는 "같으면 안 된다"예요.
        assertThat(idOf(b)).isNotEqualTo(idOf(a));
        // 확인 3. 남이 받은 일정을 장부에서 꺼내서, 주인 칸(userId)이 남의 회원 번호인지 봐요.
        // - findById(번호): 그 번호의 일정을 찾아요. 있을 수도 없을 수도 있어서 Optional 상자에 담겨 와요.
        // - orElseThrow(): 상자에 값이 있으면 꺼내고, 없으면 문제를 일으켜서 테스트를 실패시켜요.
        assertThat(scheduleRepository.findById(idOf(b)).orElseThrow().getUserId()).isEqualTo(userIdOf(other));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 모양이 이상한 요청 번호는 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 요청 번호는 영문, 숫자, 빼기 기호(-)만 쓸 수 있고 1자부터 64자까지예요.
    //   이 모양이 아니면 400(보낸 내용이 잘못됐어요)으로 거절하고 일정을 만들지 않아요.
    //   이 규칙은 CalendarController 의 isRequestId 메서드에 있어요.
    //   길이 64 는 Schedule 의 REQUEST_ID_MAX 에 적혀 있어요.
    // [왜 이 테스트가 있나요] 요청 번호는 장부의 request_id 칸에 그대로 적혀요.
    //   주문서의 칸을 확인하는 이 규칙을 누가 지우거나 숫자를 잘못 고쳐도 다른 테스트는 모두 통과해요.
    //   그러면 아주 긴 글자나 엉뚱한 글자가 걸러지지 않고 장부까지 가요.
    //   마지막 줄은 거꾸로 "딱 64자는 받아 준다"를 확인해요. 64자까지 막아 버리는 실수를 잡아요.
    // [따라가 보기]
    //   1) 가짜 회원을 만들어요.
    //   2) 이상한 번호 네 가지를 차례로 보내고, 모두 400 인지 확인해요.
    //   3) 딱 64자인 번호를 보내고, 201 인지 확인해요.
    @Test
    void oddRequestIdsAreRefused() throws Exception {
        // 준비. 가짜 회원을 만들어요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "reqid-odd@example.com", "이상", "STUDENT", "SOLO");
        // 너무 긴 번호. "a".repeat(65) 는 a 를 65번 이어 붙인 글자예요. 64자를 한 자 넘어서 400 이에요.
        assertThat(add(session, "a".repeat(65)).getResponse().getStatus()).isEqualTo(400);
        // 한글이 들어간 번호. 영문, 숫자, - 가 아니라서 400 이에요.
        assertThat(add(session, "한글번호").getResponse().getStatus()).isEqualTo(400);
        // 빈칸이 들어간 번호. 빈칸도 허락된 글자가 아니라서 400 이에요.
        assertThat(add(session, "with space").getResponse().getStatus()).isEqualTo(400);
        // 빈 글자. null(칸이 아예 없음)과 달라요. 칸은 있는데 내용이 0자라서 400 이에요.
        assertThat(add(session, "").getResponse().getStatus()).isEqualTo(400);
        // 딱 64자인 번호. 허락된 가장 긴 길이라서 받아 주고, 일정이 새로 생겨요(201).
        assertThat(add(session, "a".repeat(64)).getResponse().getStatus()).isEqualTo(201);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 번호가 같은 순간에 열 번 와도 일정은 하나만 생긴다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 번호가 같은 순간에 열 번 와도(화면이 다시 보내기를 겹쳐 보냄)
    //   일정은 하나만 생기고, 열 번 모두 그 일정을 받아요.
    // [왜 이 테스트가 있나요] 첫 번째 테스트는 한 번 끝난 뒤에 다시 보내요.
    //   그런데 두 요청이 거의 같은 순간에 오면, 둘 다 "아직 없네" 하고 각자 새로 만들 수 있어요.
    //   주방(CalendarService 의 createSchedule)은 이것을 막으려고 먼저 회원 줄을 잠가요.
    //   잠근다는 것은 "이 회원의 일은 한 번에 하나씩만 처리한다"는 뜻이에요.
    //   그래서 뒤에 온 요청은 앞의 것이 끝난 뒤에 찾고, 먼저 만든 일정을 받아요.
    //   누가 잠그는 줄을 빼거나 찾는 순서를 잠그기 앞으로 옮기면 이 테스트가 잡아요.
    //   순서대로 한 번씩만 보내는 다른 테스트로는 이 실수가 보이지 않아요.
    // [따라가 보기]
    //   1) 가짜 회원을 만들고, 똑같은 "일정 만들기" 일을 10개 준비해요.
    //   2) Together 로 10개를 거의 같은 순간에 시작해요.
    //   3) 결과 10개가 모두 같은 일정인지, 새로 만든 것은 딱 1번인지, 장부에 1줄인지 확인해요.
    // 이 테스트만 가짜 요청(mvc)을 쓰지 않고 주방(calendarService)을 바로 불러요.
    @Test
    void parallelRepeatsMakeOneSchedule() throws Exception {
        // 준비 1. 가짜 회원을 만들고 곧바로 회원 번호를 알아내요. 세션은 이 뒤로 쓰지 않아요.
        long userId = userIdOf(TestAccounts.surveyed(mvc, "reqid-race@example.com", "겹침", "STUDENT", "SOLO"));
        // 준비 2. 일정을 넣을 날짜예요. 2031년 10월 10일.
        LocalDate day = LocalDate.of(2031, 10, 10);
        // 준비 3. "나중에 실행할 일"을 담을 빈 목록을 만들어요.
        // (문법) List<Callable<Object>> 의 < > 는 상자에 무엇을 담는지 적는 표시예요.
        //        이것은 "결과를 하나 돌려주는 일(Callable)들의 목록"이에요.
        List<Callable<Object>> jobs = new ArrayList<>();
        // 똑같은 일을 10개 넣어요. i 가 0 부터 9 까지 한 번씩 돌아요.
        for (int i = 0; i < 10; i++) {
            // (문법) () -> ... 는 람다예요. 이름 없이 짧게 쓴 메서드예요.
            //        여기서는 바로 실행하지 않고 "이 일을 나중에 해 달라"고 목록에 넣기만 해요.
            // 일의 내용: 주방에 일정 하나를 만들어 달라고 해요.
            // - userId: 누구의 일정인지
            // - ScheduleInput(날짜, 시작 9시 0분, 끝나는 시각 없음(null), 제목 "겹친 저장",
            //   알림 없음(null), 나만 보기 아님(false))
            // - "race-1": 요청 번호. 10개 모두 같은 번호예요.
            jobs.add(() -> calendarService.createSchedule(userId,
                    new ScheduleInput(day, LocalTime.of(9, 0), null, "겹친 저장", null, false), "race-1"));
        }
        // 실행. 10개를 거의 같은 순간에 시작하고, 모두 끝날 때까지 기다려서 결과 10개를 받아요.
        // Together 는 일마다 스레드(일꾼)를 하나씩 주고 출발선에 세웠다가 한꺼번에 출발시켜요.
        // 일하다 생긴 문제(예외)도 실패로 치지 않고 결과 자리에 그대로 담아 줘요.
        List<Object> results = Together.run(jobs);

        // 확인 준비. 돌려받은 일정 번호를 담을 모음이에요. Set 은 같은 값을 한 번만 담아요.
        // 그래서 10개가 모두 같은 일정이면 이 모음에는 번호가 1개만 남아요.
        Set<Long> ids = new HashSet<>();
        // "이번에 새로 만들었다"고 답한 횟수를 세는 칸이에요. 0 에서 시작해요.
        int created = 0;
        // 결과 10개를 하나씩 꺼내 봐요.
        for (Object result : results) {
            // 결과가 Created(일정 만들기의 결과) 종류여야 해요.
            // 문제(예외)가 담겨 있으면 여기서 실패해요. 열 번 모두 문제없이 끝나야 한다는 뜻이에요.
            assertThat(result).isInstanceOf(CalendarService.Created.class);
            // (문법) (CalendarService.Created) 는 "이 결과를 Created 로 다루겠다"는 표시예요.
            //        Created 에는 schedule(일정)과 created(이번에 새로 만들었는지) 두 칸이 있어요.
            CalendarService.Created done = (CalendarService.Created) result;
            // 돌려받은 일정의 번호를 모음에 넣어요.
            ids.add(done.schedule().getId());
            // 이번에 새로 만든 것이면 1 을, 먼저 만든 것을 돌려받았으면 0 을 더해요.
            // (문법) 가 += 나 는 "가 에 나 를 더해서 다시 가 에 넣는다"예요.
            created += done.created() ? 1 : 0;
        }
        // 확인 1. 번호 모음의 크기가 1 이어야 해요. 열 번 모두 같은 일정을 받았다는 뜻이에요.
        assertThat(ids).hasSize(1);
        // 확인 2. "새로 만들었다"는 딱 1번이어야 해요. 나머지 9번은 먼저 만든 것을 돌려받은 거예요.
        assertThat(created).isEqualTo(1);
        // 확인 3. 장부를 직접 세어 봐요. 이 회원의 그날 일정은 1개여야 해요.
        assertThat(scheduleRepository.countByUserIdAndScheduleDate(userId, day)).isEqualTo(1);
    }

}
