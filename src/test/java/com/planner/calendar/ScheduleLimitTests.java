// ====================================================================================
// 이 파일 한눈에 보기: ScheduleLimitTests.java
// ====================================================================================
// [한마디로]
// "일정은 하루에 50개, 모두 합쳐 5000개까지만 넣을 수 있다"는 약속과, "일정을 빨리 찾게 해 주는
// 색인이 DB 에 실제로 있다"는 약속을 확인하는 테스트 파일이에요.
// 식당으로 치면, 가짜 손님이 주문서를 51장 내 보고 51번째가 정말 거절되는지 미리 점검하는 거예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [왜 필요한가요]
// 예전에는 일정을 끝없이 넣을 수 있었어요. 누가 일부러 쏟아부으면 DB(MySQL)가 커지고
// 느려질 수 있었어요. 또 "회원 번호로 일정을 찾는 색인"이 없어서, 달력을 열 때마다 표 전체를
// 읽었어요 (독립 리뷰 F6). 그래서 하루 50개, 모두 5000개로 막고 색인을 걸었어요.
// 이 파일이 없으면, 누가 나중에 코드를 고치다가 이 제한이나 색인을 실수로 없애도
// 아무도 모르고 지나가요. 이 파일이 있으면 그 순간 테스트가 빨간색으로 알려 줘요.
//
// [이 파일이 확인하는 것]
// - 하루에 50개까지는 들어가고, 51번째는 400 과 안내 문장으로 거절돼요.
// - 꽉 찬 날로 다른 날의 일정을 옮기는 것도 거절돼요. 제자리에서 고치는 것은 돼요.
// - 같은 순간에 10개를 한꺼번에 넣어도 50개를 넘지 않아요.
// - 한 회원의 일정이 5000개면 하나도 더 들어가지 않아요.
// - 일정, 알림, 팀원 표에 정해 둔 이름의 색인이 실제로 만들어져 있어요.
//
// [사이트에서 언제 실행되나요]
// 이 파일은 사이트에서 실행되지 않아요. 개발자가 테스트를 돌릴 때만 실행돼요.
// 다만 이 파일이 점검하는 서버 코드는 아래처럼 사이트에서 불려요.
// - 내 캘린더에서 일정 추가 양식을 내면 화면(CalendarPage.tsx 의 addSchedule)이
//   POST /api/schedules 를 보내요. 추천 화면의 "오늘 일정에 넣기"도 같은 주소로 보내요.
// - 일정을 고치고 저장하면 화면(CalendarPage.tsx 의 updateSchedule)이
//   PUT /api/schedules/번호 를 보내요.
//
// [앞뒤로 이어지는 파일]
// 이 파일(가짜 손님) → CalendarController (주문 받는 직원: 일정 만들기, 고치기)
//   → CalendarService (주방: 개수를 세고 넘으면 거절) → ScheduleRepository (창고 담당: 개수 세기)
// - 제한 숫자 50 과 5000, 색인 이름은 Schedule.java 에 적혀 있어요.
// - 가입하고 로그인한 가짜 손님은 TestAccounts.java 가 만들어 줘요.
// - 여러 일을 같은 순간에 시작시키는 일은 Together.java 가 해 줘요.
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
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - 요청(request): 브라우저가 서버에 보내는 "이거 해 주세요"예요.
// - 응답(response): 서버가 브라우저에 돌려주는 답이에요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 잘 됐는지 안 됐는지를 번호로 알려 줘요.
//   여기서는 200 잘 됐어요 / 201 새로 만들었어요 / 400 보낸 내용이 잘못됐어요 가 나와요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을 짝지어 적어요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - DB(데이터베이스): 데이터를 오래 보관하는 프로그램이에요. 서버를 껐다 켜도 내용이 남아요.
// - 표(table): DB 안의 엑셀 시트 한 장 같은 거예요. schedules 표에는 일정이 한 줄씩 들어 있어요.
// - 색인(index): 표에서 원하는 줄을 빨리 찾게 해 주는 찾아보기예요. 책 맨 뒤의 "찾아보기"처럼,
//   처음부터 끝까지 넘기지 않고 바로 그 줄로 가게 해 줘요.
// - 잠금: DB 의 줄 하나를 "지금 내가 쓰는 중"이라고 표시하는 거예요. 다른 요청은 풀릴 때까지 기다려요.
// - H2: 테스트할 때만 잠깐 쓰는 가벼운 DB 예요. 테스트가 끝나면 사라져요.
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
// - 람다(->): 이름 없이 짧게 쓴 메서드예요.
// - 스트림(.stream()): 목록의 내용을 하나씩 흘려보내면서 거르고 바꾸는 도구예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/calendar 폴더에 속해요. 캘린더(날짜 라벨, 일정)에 관한 것을 모아 둔 곳이에요.
// 테스트 파일은 src/test 아래에, 진짜 서버 코드는 src/main 아래에 같은 폴더 이름으로 들어 있어요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// (문법) import static 은 "그 클래스 안의 것을 클래스 이름 없이 바로 쓰겠다"는 뜻이에요.
//   예: MockMvcRequestBuilders.get(...) 대신 get(...) 이라고만 써도 돼요.
// - HEADER: 우리 화면이 요청에 붙이는 표시의 이름("X-Requested-With")이에요. TestAccounts 에 있어요.
// - assertThat: "결과가 이래야 한다"고 확인하는 줄을 쓸 때의 시작점이에요.
// - get, post, put: 가짜 요청을 만드는 도구예요. GET 은 "보여 주세요", POST 는 "새로 만들어 주세요",
//   PUT 은 "고쳐 주세요" 요청이에요.
// - jsonPath: 응답으로 온 JSON 에서 원하는 칸의 값을 꺼내 확인하는 도구예요.
// - status: 응답의 상태 코드(200, 400 같은 번호)를 확인하는 도구예요.
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 자바에 처음부터 들어 있는 도구들이에요.
// - Connection: DB 와 이어진 통로 하나예요. 다 쓰면 닫아야 해요.
// - DatabaseMetaData: DB 에 "어떤 표와 색인이 있는지" 물어볼 수 있는 도구예요.
// - ResultSet: DB 가 돌려준 결과 줄들이에요. 한 줄씩 넘기며 읽어요.
// - LocalDate, LocalTime: 날짜(2030-05-05)와 시각(10:00)을 담는 도구예요.
// - ArrayList, List: 여러 개를 차례로 담는 목록이에요.
// - HashSet, Set: 같은 것이 두 번 들어가지 않는 모음이에요. "이 안에 있나"를 볼 때 써요.
// - Locale: 어느 나라 말의 규칙을 쓸지 정하는 값이에요. 여기서는 대문자로 바꿀 때 써요.
// - Callable: "나중에 실행할 일 하나"를 담는 그릇이에요. 실행하면 결과를 돌려줘요.
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;

// - DataSource: DB 와 이어진 통로(Connection)를 내주는 곳이에요. 스프링이 만들어 둬요.
import javax.sql.DataSource;

// 테스트 도구(JUnit)와 스프링의 도구들이에요.
// - Test: "이 메서드는 테스트"라는 이름표(@Test)예요.
// - Autowired: "이 칸에 맞는 객체를 스프링이 넣어 달라"는 이름표(@Autowired)예요.
// - AutoConfigureTestDatabase, SpringBootTest, AutoConfigureMockMvc: 클래스 위에서 풀이해요.
// - MediaType: "보내는 내용이 어떤 양식인지"에 이름을 붙여 둔 목록이에요. 여기서는 JSON 을 골라요.
// - MockHttpSession: 테스트용 가짜 세션이에요. 로그인한 번호표 역할을 해요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - ResultActions: 가짜 요청을 보낸 뒤 받은 결과예요. 여기에 "이래야 한다"를 이어 붙여요.
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// - JsonPath: JSON 글자에서 원하는 칸의 값을 꺼내는 도구예요. (위의 jsonPath 는 확인용, 이것은 꺼내기용)
// - ScheduleInput: 일정을 만들 때 주방(CalendarService)에 넘기는 값 묶음이에요.
//   날짜, 시작 시각, 끝 시각, 제목, 알림, 나만 보기 순서로 담아요.
// - TestAccounts: 테스트에서 "가입하고 로그인한 사람"을 빠르게 만들어 주는 도우미예요.
// - Together: 테스트에서 여러 일을 "거의 같은 순간에" 시작시키는 도우미예요.
import com.jayway.jsonpath.JsonPath;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

// ------------------------------------------------------------------------------------
// ScheduleLimitTests: 일정 개수 제한과 색인을 확인하는 테스트 묶음
// ------------------------------------------------------------------------------------
// 이 묶음이 생긴 까닭 (독립 리뷰 F6):
// - 일정을 끝없이 넣을 수 있었어요.
// - 회원 번호로 일정을 찾는 색인이 없어서, 달력을 열 때마다 표 전체를 읽었어요.
// - 그러면 MySQL(우리가 쓰는 DB 프로그램)이 커지고 느려질 수 있어요.
// - 그래서 하루 50개, 모두 5000개로 막고, 색인을 걸었어요. 그 두 가지를 여기서 확인해요.
//
// 클래스 위의 이름표 세 개:
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
//   컨트롤러, 서비스, 리포지토리가 진짜 서버처럼 모두 준비돼요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
//   그래서 이 테스트가 넣은 일정 수천 개는 진짜 DB 에 남지 않아요.
// (문법) class 앞에 public 이 없어도 돼요. 테스트 도구(JUnit)가 알아서 찾아서 실행해요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ScheduleLimitTests {

    // mvc: 가짜 요청을 보내는 도구예요. 식당 비유로는 "가짜 손님을 보내는 장치"예요.
    // @Autowired 가 붙어 있어서, 우리가 new 로 만들지 않아도 스프링이 이 칸에 넣어 줘요.
    @Autowired
    private MockMvc mvc;

    // calendarService: 일정 규칙을 실제로 처리하는 주방(서비스)이에요.
    // 보통은 요청을 보내서 컨트롤러를 거치지만, "같은 순간에 여러 개 넣기" 테스트에서는
    // 주방을 바로 불러요. 그래야 여러 일을 정확히 같은 순간에 출발시키기 쉬워요.
    @Autowired
    private CalendarService calendarService;

    // scheduleRepository: 일정 장부(schedules 표)에서 꺼내고 넣는 창고 담당(리포지토리)이에요.
    // 여기서는 일정 5000개를 한 번에 넣어 두거나, 그날 일정이 몇 개인지 셀 때 써요.
    @Autowired
    private ScheduleRepository scheduleRepository;

    // dataSource: DB 와 이어진 통로를 내주는 곳이에요.
    // 맨 아래 테스트에서 DB 에 "색인이 어떤 것들이 있는지" 직접 물어볼 때 써요.
    @Autowired
    private DataSource dataSource;

    // ------------------------------------------------------------------------------
    // userIdOf: 이 세션(번호표)의 주인이 몇 번 회원인지 알아내기 (테스트끼리 쓰는 도우미)
    // ------------------------------------------------------------------------------
    // [하는 일] 서버에 "지금 로그인한 사람이 누구예요" 하고 물어서 회원 번호를 꺼내요.
    // [언제 불리나요] 주방(CalendarService)이나 창고 담당을 바로 부르는 테스트에서 불러요.
    //   그쪽 메서드는 세션이 아니라 회원 번호를 받기 때문이에요.
    // [받는 것] session = 로그인된 가짜 세션
    // [돌려주는 것] 그 회원의 번호 (예: 1)
    // (문법) throws Exception 은 "이 안에서 문제가 생기면 부른 쪽으로 그대로 넘긴다"는 표시예요.
    //   테스트에서는 문제가 넘어오면 그 테스트가 실패로 표시돼요.
    private long userIdOf(MockHttpSession session) throws Exception {
        // mvc.perform(...) 은 가짜 요청을 실제로 보내는 줄이에요.
        // get("/api/auth/me") 는 "내 정보를 보여 주세요" 요청이고, .session(session) 은 로그인된
        // 번호표를 들고 간다는 뜻이에요. andReturn() 부터는 받은 응답의 내용을 글자로 꺼내요.
        // 꺼낸 글자는 {"id":1,...} 같은 JSON 이에요.
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        // JsonPath.read(body, "$.id") 는 그 JSON 에서 id 칸의 값을 꺼내요. "$" 는 JSON 전체를 뜻해요.
        // (문법) (Number) 는 "이 값을 숫자로 다루겠다"는 표시이고, longValue() 는 long 숫자로 바꿔요.
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // add: 일정 하나를 넣는 가짜 요청 보내기 (테스트끼리 쓰는 도우미)
    // ------------------------------------------------------------------------------
    // [하는 일] 사이트에서 일정 추가 양식을 낼 때와 같은 주소(POST /api/schedules)로 요청을 보내요.
    // [받는 것] session = 로그인된 세션, date = 날짜 글자 (예: "2030-05-05"), title = 제목
    // [돌려주는 것] 요청을 보낸 결과(ResultActions). 부른 쪽이 여기에 .andExpect(...) 를 이어 붙여서
    //   "201 이어야 한다", "400 이어야 한다"를 확인해요.
    // 같은 요청을 수십 번 보내야 해서, 되풀이되는 부분을 이 메서드로 빼 두었어요.
    private ResultActions add(MockHttpSession session, String date, String title) throws Exception {
        // post("/api/schedules") 는 "일정을 새로 만들어 주세요" 요청이에요.
        // .header(HEADER, "fetch") 는 "우리 화면이 보낸 요청"이라는 표시를 붙여요. 이 표시가 없는
        // POST 요청은 문지기(CsrfHeaderInterceptor)가 403 으로 돌려보내요.
        return mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                // 보내는 내용이 JSON 양식이라고 알려 줘요.
                .contentType(MediaType.APPLICATION_JSON)
                // 보내는 내용이에요. {"date":"2030-05-05","startTime":"10:00","title":"일정0"} 모양이
                // 돼요. 시작 시각은 언제나 10:00 으로 넣어요.
                // (문법) 큰따옴표 안에 큰따옴표를 쓰려면 앞에 역슬래시를 붙여요. + 는 글자를 이어 붙여요.
                .content("{\"date\":\"" + date + "\",\"startTime\":\"10:00\",\"title\":\"" + title + "\"}"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 하루에는 일정이 50개까지만 들어간다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    //   - 같은 날에 50개까지는 201(새로 만들었어요)로 들어가요.
    //   - 51번째는 400(보낸 내용이 잘못됐어요)과 "하루에 일정은 50개까지 넣을 수 있어요."가 와요.
    //   - 다른 날의 일정을 꽉 찬 날로 옮기는 것도 같은 400 이에요.
    //   - 일정을 제자리(같은 날)에서 고치는 것은 200(잘 됐어요)이에요.
    // [왜 이 테스트가 있나요]
    //   CalendarService 의 checkRoomOn 이 그날 개수를 세서 막아요. 이 테스트가 없으면
    //   - 누가 그 검사를 지워서 다시 끝없이 넣을 수 있게 돼도 모르고 지나가요.
    //   - "넣기"만 막고 "옮기기"는 안 막아서, 다른 날에 넣은 뒤 옮기는 뒷문이 열려도 몰라요.
    //   - 거꾸로 너무 세게 막아서, 꽉 찬 날의 일정은 제목조차 못 고치게 돼도 몰라요.
    // [따라가 보기]
    //   1) 설문까지 마친 회원을 하나 만들어요.
    //   2) 2030-05-05 에 일정을 50번 넣어요. 모두 201 이어야 해요.
    //   3) 같은 날에 하나 더 넣어요. 400 과 안내 문장이 와야 해요.
    //   4) 2030-05-06 에 하나 넣어요. 다른 날이니까 201 이어야 해요.
    //   5) 그 일정을 05-05 로 옮겨 봐요. 400 이어야 해요.
    //   6) 그 일정을 05-06 그대로 두고 시각과 제목만 고쳐요. 200 이어야 해요.
    // (문법) 메서드 이름 aDayHoldsAtMostFiftySchedules 는 영어로 "하루는 일정을 많아야 50개 담는다"예요.
    //   테스트 이름은 지키는 약속을 문장처럼 적어요.
    @Test
    void aDayHoldsAtMostFiftySchedules() throws Exception {
        // 준비. 가입, 로그인, 설문까지 마친 가짜 회원을 만들고 그 세션(번호표)을 받아요.
        // 이메일, 닉네임 "많이", 상황 STUDENT(대학생), 쓰는 방식 SOLO(혼자 쓰기) 순서예요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "limit-day@example.com", "많이", "STUDENT", "SOLO");
        // 실행 1. 같은 날(2030-05-05)에 일정을 50번 넣어요.
        // (문법) for (int i = 0; i < 50; i++) 는 i 를 0 부터 49 까지 바꿔 가며 50번 되풀이해요.
        // Schedule.MAX_PER_DAY 는 Schedule.java 에 적어 둔 숫자 50 이에요. 숫자를 직접 쓰지 않아서,
        // 나중에 제한을 바꿔도 이 줄은 고치지 않아도 돼요.
        for (int i = 0; i < Schedule.MAX_PER_DAY; i++) {
            // 제목은 "일정0", "일정1" ... "일정49" 가 돼요.
            // .andExpect(status().isCreated()) 는 "응답 번호가 201(새로 만들었어요)이어야 한다"예요.
            // 한 번이라도 201 이 아니면 여기서 테스트가 실패(빨간색)해요.
            add(session, "2030-05-05", "일정" + i).andExpect(status().isCreated());
        }
        // 실행 2와 확인. 51번째를 넣어 봐요. 이번에는 거절돼야 해요.
        add(session, "2030-05-05", "넘침")
                // 응답 번호가 400(보낸 내용이 잘못됐어요)이어야 해요.
                .andExpect(status().isBadRequest())
                // jsonPath("$.message") 는 응답 JSON 의 message 칸을 가리켜요.
                // 그 값이 이 문장과 글자 하나까지 같아야 해요. 이 문장은 화면에 그대로 보이는 안내예요.
                .andExpect(jsonPath("$.message").value("하루에 일정은 50개까지 넣을 수 있어요."));

        // 여기부터 세 가지를 더 확인해요.
        // - 다른 날에는 넣을 수 있어요.
        // - 그 일정을 꽉 찬 날로 옮기는 것은 안 돼요.
        // - 제자리에서 고치는 것은 돼요.
        // 먼저 다른 날(2030-05-06)에 하나 넣어요. 201 이어야 하고, 응답 내용을 글자로 받아 둬요.
        String created = add(session, "2030-05-06", "다른 날").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        // 받은 JSON 에서 방금 만든 일정의 번호(id)를 꺼내요. 고치기 주소에 이 번호가 들어가요.
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();
        // 옮기기. put("/api/schedules/번호") 는 "이 번호의 일정을 고쳐 주세요" 요청이에요.
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        // 날짜를 꽉 찬 05-05 로 바꿔서 보내요.
                        // 고치기 요청은 privateToMe(나만 보기)와 revision(판 번호)을 꼭 같이 보내야 해요.
                        // 판 번호는 일정을 고칠 때마다 1씩 늘어나는 숫자예요. 방금 만든 일정은 0 이에요.
                        .content("{\"date\":\"2030-05-05\",\"startTime\":\"10:00\",\"title\":\"옮김\",\"privateToMe\":false,\"revision\":0}"))
                // 옮겨 갈 날이 이미 50개라서 400 과 같은 안내 문장이 와야 해요.
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("하루에 일정은 50개까지 넣을 수 있어요."));
        // 제자리에서 고치기. 날짜는 05-06 그대로 두고 시작 시각과 제목만 바꿔요.
        // 위의 옮기기는 거절돼서 아무것도 바뀌지 않았으므로, 판 번호는 아직 0 이에요.
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-05-06\",\"startTime\":\"11:00\",\"title\":\"제자리\",\"privateToMe\":false,\"revision\":0}"))
                // 날짜가 바뀌지 않으면 서버는 그날 개수를 세지 않아요. 200(잘 됐어요)이어야 해요.
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 순간에 여러 개를 넣어도 하루 50개를 넘지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    //   같은 회원이 같은 순간에 여러 개를 넣어도, 서버가 회원 줄을 잠그고 차례로 세므로
    //   50개를 넘지 않아요. 45개가 있는 날에 10개가 한꺼번에 오면 5개만 들어가요.
    // [왜 이 테스트가 있나요]
    //   "세어 보고 → 50개가 안 되면 → 넣는다"는 두 걸음이에요. 잠그지 않으면 요청 10개가
    //   동시에 세어서 모두 "45개네, 자리 있네"라고 보고, 10개가 다 들어가 55개가 돼요.
    //   식당으로 치면 남은 자리가 5개인데 직원 10명이 동시에 장부를 보고 손님을 10명 받는 거예요.
    //   CalendarService 의 createSchedule 은 세기 전에 lockUser 로 회원 줄을 잠가서 이것을 막아요.
    //   이 테스트가 없으면 누가 그 잠그는 줄을 지워도, 하나씩 넣는 위의 테스트는 그대로 통과해서
    //   아무도 모르고 지나가요.
    // [따라가 보기]
    //   1) 회원을 만들고 회원 번호를 알아내요.
    //   2) 2030-06-06 에 일정 45개를 미리 넣어 둬요.
    //   3) 같은 날에 넣는 일 10개를 만들어서 같은 순간에 출발시켜요.
    //   4) 성공이 정확히 5개, 규칙에 걸린 것이 정확히 5개인지 봐요.
    //   5) DB 에 그날 일정이 정확히 50개인지 세어 봐요.
    // (문법) parallelAddsCannotGoOverTheDailyLimit 는 "동시에 넣어도 하루 제한을 못 넘는다"예요.
    @Test
    void parallelAddsCannotGoOverTheDailyLimit() throws Exception {
        // 준비 1. 설문까지 마친 회원을 만들고, 위의 userIdOf 로 그 회원의 번호를 알아내요.
        long userId = userIdOf(TestAccounts.surveyed(mvc, "limit-race@example.com", "동시", "STUDENT", "SOLO"));
        // 일정을 넣을 날이에요. LocalDate.of(2030, 6, 6) 은 2030년 6월 6일이에요.
        LocalDate day = LocalDate.of(2030, 6, 6);
        // 준비 2. 그날에 45개(50 - 5)를 미리 넣어 둬요. 이제 남은 자리는 5개예요.
        for (int i = 0; i < Schedule.MAX_PER_DAY - 5; i++) {
            // 이번에는 요청을 보내지 않고 주방(CalendarService)의 createSchedule 을 바로 불러요.
            // ScheduleInput 에는 날짜, 시작 09:00, 끝 시각 없음(null), 제목 "미리0"..., 알림 없음(null),
            // 나만 보기 아님(false)을 담아요. 마지막 null 은 요청 번호가 없다는 뜻이에요.
            calendarService.createSchedule(userId, new ScheduleInput(day, LocalTime.of(9, 0), null, "미리" + i, null, false),
                    null);
        }
        // 준비 3. "나중에 실행할 일" 10개를 담을 목록을 만들어요.
        // (문법) List<Callable<Object>> 는 "실행하면 결과를 돌려주는 일들의 목록"이에요.
        List<Callable<Object>> jobs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            // 제목은 "동시0" ... "동시9" 예요.
            String title = "동시" + i;
            // (문법) () -> ... 는 람다예요. 지금 실행하지 않고, "이렇게 할 일"을 목록에 담아만 둬요.
            // 담는 일은 위와 같아요. 같은 회원, 같은 날에 일정 하나를 넣어요.
            jobs.add(() -> calendarService.createSchedule(userId,
                    new ScheduleInput(day, LocalTime.of(9, 0), null, title, null, false), null));
        }
        // 실행. Together.run 이 일 10개를 출발선에 세웠다가 한꺼번에 출발시켜요.
        // 결과 10개가 목록으로 돌아와요. 성공한 일은 CalendarService.Created 를, 규칙에 걸린 일은
        // 던져진 예외(CalendarRuleException)를 결과 자리에 그대로 담아 줘요.
        List<Object> results = Together.run(jobs);

        // 확인 1. 성공한 것이 정확히 5개여야 해요.
        // results.stream() 으로 결과를 하나씩 흘려보내고, filter 로 Created 인 것만 남겨서 count 로 세요.
        // (문법) r instanceof CalendarService.Created 는 "r 이 Created 종류인가"를 묻는 거예요.
        // assertThat(...).isEqualTo(5) 는 "그 수가 5 여야 한다"예요. 다르면 테스트가 실패해요.
        assertThat(results.stream().filter(r -> r instanceof CalendarService.Created).count()).isEqualTo(5);
        // 확인 2. 규칙에 걸려 거절된 것도 정확히 5개여야 해요. 다른 고장으로 실패한 것이 섞이면 안 돼요.
        assertThat(results.stream().filter(r -> r instanceof CalendarRuleException).count()).isEqualTo(5);
        // 확인 3. 창고 담당에게 그날 일정 수를 직접 세게 해요. 정확히 50개여야 해요.
        // 결과만 믿지 않고 장부(DB)를 다시 세어 보는 거예요.
        assertThat(scheduleRepository.countByUserIdAndScheduleDate(userId, day)).isEqualTo(Schedule.MAX_PER_DAY);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 한 회원의 일정은 모두 합쳐 5000개까지만 들어간다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    //   일정이 이미 5000개인 회원이 하나 더 넣으면 400 과
    //   "일정은 모두 5000개까지 넣을 수 있어요. 지난 일정을 지운 뒤 넣어 주세요."가 와요.
    // [왜 이 테스트가 있나요]
    //   하루 50개 제한만 있으면, 날짜를 바꿔 가며 넣어서 얼마든지 쌓을 수 있어요.
    //   그래서 CalendarService 의 createSchedule 이 전체 개수도 세요. 이 테스트가 없으면
    //   그 검사가 빠지거나 숫자가 틀어져도, 5000개를 손으로 넣어 볼 사람이 없어서 모르고 지나가요.
    // [따라가 보기]
    //   1) 회원을 만들고 회원 번호를 알아내요.
    //   2) 일정 5000개를 창고 담당에게 한 번에 넣게 해요. (하루에 40개씩 나눠서)
    //   3) 비어 있는 날에 하나 더 넣는 요청을 보내요.
    //   4) 400 과 안내 문장이 오는지 봐요.
    // (문법) anAccountHoldsAtMostFiveThousandSchedules 는 "한 계정은 일정을 많아야 5000개 담는다"예요.
    @Test
    void anAccountHoldsAtMostFiveThousandSchedules() throws Exception {
        // 준비 1. 회원을 만들어요. 이번에는 세션도 뒤에서 쓰므로 변수에 담아 둬요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "limit-total@example.com", "전부", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        // 준비 2. 일정 5000개를 담을 목록을 만들어요.
        List<Schedule> many = new ArrayList<>();
        // Schedule.MAX_PER_USER 는 Schedule.java 에 적어 둔 숫자 5000 이에요.
        for (int i = 0; i < Schedule.MAX_PER_USER; i++) {
            // new Schedule(...) 로 일정 카드를 직접 만들어요. 아직 DB 에 넣은 것은 아니에요.
            // 날짜는 2040-01-01 에서 (i / 40)일 뒤예요. (문법) 정수끼리 나누면 소수점 아래를 버려요.
            // i 가 0~39 면 0일 뒤, 40~79 면 1일 뒤가 돼서, 하루에 40개씩 125일에 나눠 담겨요.
            // 하루 50개 제한에 걸리지 않는 모양으로 만들어 두는 거예요.
            // 나머지는 시작 08:00, 끝 시각 없음, 제목 "옛0"..., 알림 없음, 나만 보기 아님이에요.
            many.add(new Schedule(userId, LocalDate.of(2040, 1, 1).plusDays(i / 40), LocalTime.of(8, 0), null, "옛" + i,
                    null, false));
        }
        // 목록에 담은 5000개를 창고 담당이 DB 에 한꺼번에 넣어요.
        // 요청을 5000번 보내면 너무 오래 걸려서, 주문 창구를 거치지 않고 장부에 바로 적는 거예요.
        scheduleRepository.saveAll(many);

        // 실행과 확인. 이제 진짜 요청으로 하나 더 넣어 봐요.
        // 2041-01-01 은 일정이 하나도 없는 날이에요. 그래서 거절된다면 하루 제한 때문이 아니라
        // 전체 5000개 제한 때문이에요.
        add(session, "2041-01-01", "하나 더")
                // 400(보낸 내용이 잘못됐어요)이어야 해요.
                .andExpect(status().isBadRequest())
                // 안내 문장도 글자 하나까지 같아야 해요. 무엇을 하면 되는지(지난 일정 지우기)까지 알려 줘요.
                .andExpect(jsonPath("$.message").value("일정은 모두 5000개까지 넣을 수 있어요. 지난 일정을 지운 뒤 넣어 주세요."));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 빨리 찾기 위한 색인이 DB 에 실제로 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    //   아래 색인들이 정해 둔 이름으로 DB 에 만들어져 있어요.
    //   - schedules 표: idx_schedules_user_date (이 회원의 이 달 일정 찾기),
    //     idx_schedules_remind (알릴 때가 된 일정 찾기)
    //   - notifications 표: idx_notifications_user_read
    //   - team_members 표: idx_team_members_team
    // [왜 이 테스트가 있나요]
    //   색인은 없어도 사이트가 똑같이 움직여요. 느려질 뿐이에요. 그래서 누가 Schedule.java 같은
    //   파일의 @Table 안 색인 줄을 실수로 지워도, 다른 테스트는 모두 통과해서 알 수가 없어요.
    //   일정이 많이 쌓인 뒤에야 "달력이 느리다"로 드러나요. 이 테스트가 그 실수를 바로 잡아 줘요.
    //   실제 서버의 DB 에는 ddl-auto 라는 설정이 색인을 만들어 줘요. ddl-auto 는 "자바 코드에 적힌
    //   표와 색인 모양대로 DB 를 스스로 맞추라"는 설정이에요. 여기서는 테스트용 DB 에도
    //   같은 이름으로 생기는지 봐요.
    // [따라가 보기]
    //   1) DB 와 이어진 통로를 하나 받아요.
    //   2) DB 에 "어떤 색인이 있는지" 물어볼 도구를 꺼내요.
    //   3) 표마다 색인 이름을 모아서, 정해 둔 이름이 그 안에 있는지 봐요.
    // (문법) theLookupIndexesExist 는 "찾기용 색인이 존재한다"예요.
    @Test
    void theLookupIndexesExist() throws Exception {
        // dataSource.getConnection() 으로 DB 와 이어진 통로를 하나 받아요.
        // (문법) try ( ... ) { } 는 괄호 안에서 연 것을 중괄호가 끝날 때 자바가 알아서 닫아 줘요.
        // 통로를 닫지 않고 두면 쌓여서 DB 가 새 통로를 못 내주게 되므로 꼭 닫아야 해요.
        try (Connection connection = dataSource.getConnection()) {
            // DB 에 "표와 색인이 어떻게 생겼는지" 물어볼 수 있는 도구를 꺼내요.
            DatabaseMetaData meta = connection.getMetaData();
            // 아래의 indexNames 로 SCHEDULES 표의 색인 이름을 모두 모아요.
            // .contains(...) 는 "이 이름들이 그 안에 들어 있어야 한다"예요. 하나라도 없으면 실패해요.
            // 이름을 대문자로 적은 것은, indexNames 가 이름을 모두 대문자로 바꿔서 주기 때문이에요.
            assertThat(indexNames(meta, "SCHEDULES")).contains("IDX_SCHEDULES_USER_DATE", "IDX_SCHEDULES_REMIND");
            // 위와 같은 방식으로 알림 표(notifications)의 색인을 확인해요.
            assertThat(indexNames(meta, "NOTIFICATIONS")).contains("IDX_NOTIFICATIONS_USER_READ");
            // 위와 같은 방식으로 팀원 표(team_members)의 색인을 확인해요.
            assertThat(indexNames(meta, "TEAM_MEMBERS")).contains("IDX_TEAM_MEMBERS_TEAM");
        }
    }

    // ------------------------------------------------------------------------------
    // indexNames: 표 하나에 걸린 색인 이름을 모두 모으기 (테스트끼리 쓰는 도우미)
    // ------------------------------------------------------------------------------
    // [하는 일] DB 에 "이 표에 어떤 색인이 있어요" 하고 물어서, 이름을 대문자로 바꿔 모아요.
    // [언제 불리나요] 바로 위의 theLookupIndexesExist 테스트가 표마다 한 번씩 불러요.
    // [받는 것] meta = DB 에 물어보는 도구, table = 표 이름 (예: "SCHEDULES")
    // [돌려주는 것] 색인 이름의 모음 (예: IDX_SCHEDULES_USER_DATE, IDX_SCHEDULES_REMIND, ...)
    // (문법) static 은 객체를 만들지 않고도 쓸 수 있다는 표시예요. 이 메서드는 위의 필드(mvc 등)를
    //   쓰지 않고 받은 값만으로 일해서 static 으로 두었어요.
    private static Set<String> indexNames(DatabaseMetaData meta, String table) throws Exception {
        // 이름을 담을 빈 모음을 만들어요. Set 은 같은 이름이 두 번 들어가지 않아요.
        // 색인 하나가 열 두 개에 걸려 있으면 DB 가 같은 이름을 두 줄로 알려 주는데, 한 번만 담겨요.
        Set<String> names = new HashSet<>();
        // getIndexInfo 는 그 표의 색인 정보를 줄 단위로 돌려줘요.
        // 앞의 null 두 개는 "DB 안의 구역을 따로 가리지 않는다"는 뜻이에요.
        // 첫 번째 false 는 "겹침 금지 색인만이 아니라 모든 색인을 달라"예요.
        // 두 번째 false 는 "어림한 값이 아니라 정확한 값을 달라"예요.
        // 결과(ResultSet)도 다 쓰면 닫아야 해서 try ( ... ) 안에서 열어요.
        try (ResultSet rs = meta.getIndexInfo(null, null, table, false, false)) {
            // (문법) while (조건) { } 은 조건이 맞는 동안 되풀이해요.
            // rs.next() 는 다음 줄로 넘어가요. 줄이 더 있으면 true, 없으면 false 를 줘요.
            while (rs.next()) {
                // 지금 줄에서 INDEX_NAME 칸(색인 이름)의 글자를 꺼내요.
                String name = rs.getString("INDEX_NAME");
                // 이름이 비어 있는(null) 줄도 있을 수 있어서, 있을 때만 담아요.
                // (문법) != 는 "같지 않다"예요.
                if (name != null) {
                    // 이름을 모두 대문자로 바꿔서 담아요. DB 마다 이름을 대문자로 주기도 하고
                    // 소문자로 주기도 해서, 한쪽으로 맞춰 두면 비교할 때 틀어지지 않아요.
                    // Locale.ROOT 는 "어느 나라 말의 규칙도 타지 않고 바꾸라"는 뜻이에요.
                    names.add(name.toUpperCase(Locale.ROOT));
                }
            }
        }
        // 다 모은 이름들을 돌려줘요.
        return names;
    }

}
