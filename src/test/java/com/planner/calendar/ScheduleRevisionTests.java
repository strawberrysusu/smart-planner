// ====================================================================================
// 이 파일 한눈에 보기: ScheduleRevisionTests.java
// ====================================================================================
// [한마디로]
// 일정을 고치거나 지울 때 "낡은 화면"이 최신 내용을 몰래 덮어쓰지 못하게 막는 규칙을 점검하는
// 테스트 모음이에요. 식당으로 치면, 가짜 손님에게 "어제 받은 옛 주문서"를 들려 보내서
// 주방(CalendarService)이 "이 주문서는 낡았어요" 하고 돌려보내는지 확인하는 거예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [먼저 알아 둘 것: 판 번호(revision)]
// 일정마다 "지금까지 몇 번 고쳤는지"를 세는 번호가 붙어 있어요. 이것이 판 번호예요.
// - 일정을 처음 만들면 0 이에요. (Schedule 의 생성자)
// - 고칠 때마다 1 씩 올라가요. (Schedule 의 update 메서드)
// - 화면은 일정을 받을 때 판 번호도 같이 받아 두었다가, 고치기나 지우기를 보낼 때 그대로 돌려보내요.
// - 서버는 "화면이 들고 온 번호"와 "장부(DB)에 적힌 지금 번호"가 같을 때만 고치거나 지워요.
//   다르면 그사이 다른 화면에서 누가 고친 것이므로, 아무것도 바꾸지 않고 409 로 답해요.
//
// [왜 필요한가요]
// 실제로 있었던 문제예요 (독립 리뷰 B2·C1·D1·E1). 같은 일정을 PC 와 휴대폰에 둘 다 열어 두고,
// 휴대폰에서 "나만 보기"를 켰어요. PC 의 고치기 칸은 이 사실을 모르는 낡은 화면이에요.
// 그 PC 에서 시각만 바꿔 저장했더니, 낡은 값("나만 보기" 꺼짐)까지 함께 저장되어 일정이 다시
// 공유로 바뀌었고 팀원에게 제목이 보였어요. 이 파일은 그 일이 다시 생기지 않는지 지켜봐요.
// 이 파일이 없으면, 누가 CalendarService 의 판 번호 비교를 실수로 지워도 아무도 모르고 넘어가요.
//
// [이 파일이 확인하는 것]
// - 낡은 판 번호로 고치면 409 이고, "나만 보기"와 시각이 그대로 남는다
// - 판 번호나 "나만 보기"를 빼고 보낸 고치기는 400 이고, 아무것도 바뀌지 않는다
// - 낡은 판 번호로 지우거나 판 번호 없이 지우면 막히고, 남의 일정은 404 다
// - 같은 판 번호로 두 화면이 같은 순간에 저장하면 하나만 저장된다
//
// [앞뒤로 이어지는 파일]
// 이 파일(가짜 손님) → CsrfHeaderInterceptor 같은 문지기 → CalendarController(주문 받는 직원)
// → CalendarService(주방) → ScheduleRepository(창고 담당) → DB(장부)
// 준비물은 TestAccounts(가짜 회원 만들기)와 Together(여러 일을 같은 순간에 시작하기)에서 빌려요.
// 팀 만들기와 팀 캘린더는 TeamController 와 TeamService 가 맡아요.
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
// - 판 번호(revision): 일정을 고칠 때마다 1 씩 올라가는 번호예요. 처음 만들면 0 이에요.
// - 낡은 화면: 다른 탭이나 다른 기기에서 바뀐 것을 아직 모르는 화면이에요.
// - 요청(request): 브라우저가 서버에 보내는 "이거 해 주세요"예요.
// - 응답(response): 서버가 브라우저에 돌려주는 답이에요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 잘 됐는지 안 됐는지를 번호로 알려 줘요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을 짝지어 적어요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - 줄 잠금: DB 의 한 줄을 "지금 내가 쓰는 중"이라고 표시하는 거예요. 다른 요청은 끝날 때까지 기다려요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부 없던 일이 돼요.
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
// - 람다(->): 이름 없이 짧게 쓴 메서드예요.
// - 스트림(.stream()): 목록의 내용을 하나씩 흘려보내면서 거르고 바꾸는 도구예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/calendar 폴더(패키지)에 속해요. 캘린더와 일정에 관한 코드를 모아 둔 곳이에요.
// 테스트 파일이라 src/main 이 아니라 src/test 아래에 있지만, 폴더 이름은 똑같이 맞춰 두었어요.
package com.planner.calendar;

// [가져오기(import) 1: static 이 붙은 것]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// (문법) import static 은 도구의 이름만 짧게 쓰겠다는 뜻이에요.
//        원래는 MockMvcRequestBuilders.get(...) 이라고 써야 하는데, get(...) 만 써도 되게 해 줘요.
// - HEADER: TestAccounts 에 적어 둔 글자 "X-Requested-With" 예요. 우리 화면이 보낸 요청이라는 표시의 이름이에요
// - assertThat: "이 값이 이래야 한다"고 확인하는 도구
// - delete, get, post, put: 지우기, 보여 주기, 만들기, 고치기 종류의 가짜 요청을 만드는 도구
// - jsonPath: 응답으로 온 JSON 안에서 원하는 칸 하나를 집어내는 도구
// - status: 응답의 상태 코드(200, 409 같은 번호)를 확인하는 도구
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// [가져오기(import) 2: 자바 기본 도구]
// - ArrayList, List: 여러 개를 차례로 담는 목록
// - Callable: "나중에 실행할 일 하나"를 담는 상자. 실행하면 결과를 돌려줘요
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

// [가져오기(import) 3: 테스트와 스프링 도구]
// - Test: "이 메서드는 테스트"라는 이름표
// - Autowired: "스프링이 만들어 둔 객체를 이 칸에 넣어 달라"는 이름표
// - AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표
// - SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표
// - AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표
// - MediaType: "보내는 내용이 JSON 이다" 같은 내용의 종류에 이름을 붙여 둔 목록
// - MockHttpSession: 테스트용 가짜 세션. 로그인한 사람의 번호표 역할을 해요
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구
// - ResultActions: 가짜 요청을 보낸 뒤 받은 결과. 여기에 andExpect 를 이어 붙여 확인해요
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// [가져오기(import) 4: 그 밖의 도구]
// - JsonPath: JSON 글자에서 원하는 칸의 값을 꺼내는 도구 (위의 jsonPath 는 확인용, 이것은 꺼내기용)
// - TestAccounts: 테스트용 가짜 회원을 가입시키고 로그인시켜 주는 우리 도구 (src/test 의 support 폴더)
// - Together: 여러 일을 같은 순간에 시작시키는 우리 도구 (같은 폴더)
import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

// ------------------------------------------------------------------------------------
// ScheduleRevisionTests: 일정의 판 번호 규칙을 점검하는 테스트 묶음
// ------------------------------------------------------------------------------------
// 이 테스트들이 생긴 까닭 (독립 리뷰 B2·C1·D1·E1):
// 낡은 고치기 칸(다른 탭이나 다른 기기에서 바뀐 것을 모르는 화면)이 저장하면, "나만 보기" 일정이
// 다시 공유로 바뀌어 팀원에게 제목이 보였어요.
// 그래서 약속을 이렇게 정했어요.
// 1) 화면은 자기가 받은 판 번호(revision)를 고치기와 지우기에 같이 보내요.
// 2) 서버는 먼저 그 일정 줄을 잠가요. (같은 줄을 건드리는 다른 요청은 기다려요)
// 3) 지금 판 번호와 다르면 아무것도 바꾸지 않고 409(이미 있는 것과 부딪혀요)로 답해요.
//
// 클래스 위의 이름표 세 개는 이런 뜻이에요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
//   컨트롤러, 서비스, 리포지토리가 진짜처럼 다 만들어져요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
//   그래서 테스트가 만든 가짜 회원과 일정은 진짜 장부에 남지 않아요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ScheduleRevisionTests {

    // mvc: 가짜 요청을 보내는 도구(MockMvc)예요. 가짜 손님 역할을 해요.
    // @Autowired 는 "스프링이 만들어 둔 것을 이 칸에 넣어 달라"는 이름표예요. 우리가 new 로 만들지 않아요.
    @Autowired
    private MockMvc mvc;

    // calendarService: 일정을 실제로 고치는 주방(CalendarService)이에요.
    // 마지막 테스트에서 가짜 요청을 거치지 않고 주방의 메서드를 직접 부를 때 써요.
    @Autowired
    private CalendarService calendarService;

    // scheduleRepository: 일정 장부를 맡은 창고 담당(ScheduleRepository)이에요.
    // 테스트가 끝에 "장부에 정말 남아 있는지, 정말 지워졌는지"를 직접 들여다볼 때 써요.
    @Autowired
    private ScheduleRepository scheduleRepository;

    // ------------------------------------------------------------------------------
    // userIdOf: 이 번호표(세션)를 든 사람의 회원 번호 알아내기 (테스트를 돕는 메서드)
    // ------------------------------------------------------------------------------
    // [하는 일] "나는 누구인가요" 주소(GET /api/auth/me)에 물어서 회원 번호를 꺼내요.
    // [언제 불리나요] 마지막 테스트가 주방을 직접 부를 때 회원 번호가 필요해서 불러요.
    // [받는 것] session = 로그인한 가짜 회원의 번호표
    // [돌려주는 것] 그 회원의 번호 (예: 7)
    // (문법) throws Exception 은 "이 안에서 문제가 생기면 그대로 밖으로 알린다"는 뜻이에요.
    //        테스트에서는 문제가 생기면 그 테스트가 빨간색으로 실패해요.
    private long userIdOf(MockHttpSession session) throws Exception {
        // mvc.perform(...) 은 가짜 요청을 하나 보내는 줄이에요.
        // get("/api/auth/me") 는 "내 정보를 보여 주세요" 요청이고, .session(session) 은 번호표를 같이 내미는 거예요.
        // 뒤의 andReturn().getResponse().getContentAsString() 은 돌아온 응답의 내용을 글자로 꺼내요.
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        // JsonPath.read(body, "$.id") 는 응답 JSON 에서 id 칸의 값을 꺼내요. "$" 는 JSON 의 맨 바깥을 뜻해요.
        // (문법) (Number) 는 "이 값을 숫자로 다루겠다"는 표시이고, longValue() 는 그것을 큰 정수(long)로 바꿔요.
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // putSchedule: 일정 고치기 요청 보내기 (테스트를 돕는 메서드)
    // ------------------------------------------------------------------------------
    // [하는 일] PUT /api/schedules/일정번호 요청을 보내요. 화면에서 고치기를 저장할 때와 같은 요청이에요.
    //           CalendarController 의 updateSchedule 메서드가 이 요청을 받아요.
    // [받는 것] session = 누가 보내는지(번호표), id = 고칠 일정 번호, json = 고칠 내용을 적은 JSON 글자
    // [돌려주는 것] 요청의 결과(ResultActions). 부른 쪽이 여기에 andExpect 를 붙여서 확인해요.
    private ResultActions putSchedule(MockHttpSession session, long id, String json) throws Exception {
        // put(주소) 는 "고쳐 주세요" 요청이에요. "/api/schedules/" + id 는 "/api/schedules/12" 같은 주소가 돼요.
        // header(HEADER, "fetch") 는 "우리 화면이 보낸 요청"이라는 표시(X-Requested-With)를 붙여요.
        // 이 표시가 없으면 문지기(CsrfHeaderInterceptor)가 바꾸는 요청을 403 으로 막아요.
        return mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                // contentType 은 "보내는 내용이 JSON 이다"라고 알리고, content 는 그 내용을 실어요.
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    // ------------------------------------------------------------------------------
    // edit: 고치기 요청에 실을 JSON 글자 만들기 (테스트를 돕는 메서드)
    // ------------------------------------------------------------------------------
    // [하는 일] 날짜(2030-12-20)와 제목("산부인과 진료")은 고정해 두고, 세 가지만 바꿔 가며 JSON 을 만들어요.
    // [받는 것] start = 시작 시각 (예: "15:00"), privateToMe = "나만 보기"를 켰는지 (true 가 켬),
    //           revision = 화면이 받았다고 치는 판 번호 (예: 0)
    // [돌려주는 것] 예: edit("15:00", false, 0) 은 아래와 같은 글자가 돼요.
    //   {"date":"2030-12-20","startTime":"15:00","title":"산부인과 진료","privateToMe":false,"revision":0}
    // (문법) static 은 객체를 만들지 않고도 쓸 수 있다는 표시예요.
    // (문법) 글자 안에 큰따옴표를 넣으려면 앞에 꺾인 빗금을 하나 붙여야 해서 코드가 복잡해 보여요.
    //        + 는 글자를 이어 붙여요.
    private static String edit(String start, boolean privateToMe, long revision) {
        return "{\"date\":\"2030-12-20\",\"startTime\":\"" + start + "\",\"title\":\"산부인과 진료\",\"privateToMe\":"
                + privateToMe + ",\"revision\":" + revision + "}";
    }

    // ------------------------------------------------------------------------------
    // sharedScheduleInATeam: 테스트의 "준비" 단계를 한 번에 해 주는 메서드
    // ------------------------------------------------------------------------------
    // [하는 일] 팀장(owner)과 팀원(teammate)이 같은 팀에 있고, 팀장에게 공유 일정 하나가 있는 상태를 만들어요.
    // [받는 것] owner = 팀장의 번호표, teammate = 팀원의 번호표, name = 만들 팀의 이름
    // [돌려주는 것] 방금 만든 일정의 번호
    // [따라가 보기] 1) 팀장이 팀을 만들어요. 2) 응답에서 초대 코드를 꺼내요.
    //   3) 팀원이 그 코드로 팀에 들어와요. 4) 팀장이 일정을 하나 만들어요. 5) 그 일정 번호를 돌려줘요.
    private long sharedScheduleInATeam(MockHttpSession owner, MockHttpSession teammate, String name) throws Exception {
        // 1단계. 팀장이 팀을 만들어요. post(주소) 는 "새로 만들어 주세요" 요청이에요.
        String team = mvc.perform(post("/api/teams").session(owner).header(HEADER, "fetch")
                        // 팀 이름을 JSON 으로 실어 보내요. 예: {"name":"판 번호 팀"}
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"))
                // andExpect(...) 는 "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패해요.
                // status().isCreated() 는 상태 코드가 201(새로 만들었어요)인지 봐요.
                .andExpect(status().isCreated())
                // 확인이 끝나면 응답 내용을 글자로 꺼내서 team 에 담아요.
                .andReturn().getResponse().getContentAsString();
        // 2단계. 응답 JSON 의 team 칸 안에 있는 inviteCode(초대 코드) 칸의 값을 꺼내요.
        String code = JsonPath.read(team, "$.team.inviteCode");
        // 3단계. 팀원이 그 초대 코드로 팀에 들어와요. 이제 둘은 같은 팀이에요.
        mvc.perform(post("/api/teams/join").session(teammate).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                // status().isOk() 는 상태 코드가 200(잘 됐어요)인지 봐요.
                .andExpect(status().isOk());
        // 4단계. 팀장이 일정을 만들어요. CalendarController 의 createSchedule 메서드가 받아요.
        String created = mvc.perform(post("/api/schedules").session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        // 2030년 12월 20일 14:00 "산부인과 진료". "나만 보기"는 보내지 않았어요.
                        // 만들 때 "나만 보기"를 보내지 않으면 팀원에게 공유하는 일정이 돼요.
                        .content("{\"date\":\"2030-12-20\",\"startTime\":\"14:00\",\"title\":\"산부인과 진료\"}"))
                .andExpect(status().isCreated())
                // jsonPath("$.privateToMe").value(false) 는 응답 JSON 의 privateToMe 칸이 false 인지 봐요.
                // 곧 "나만 보기"가 꺼진 공유 일정으로 만들어졌는지 확인해요.
                .andExpect(jsonPath("$.privateToMe").value(false))
                // 방금 만든 일정의 판 번호는 0 이어야 해요.
                .andExpect(jsonPath("$.revision").value(0))
                .andReturn().getResponse().getContentAsString();
        // 5단계. 응답에서 일정 번호(id)를 꺼내 큰 정수로 바꿔서 돌려줘요.
        return ((Number) JsonPath.read(created, "$.id")).longValue();
    }

    private ResultActions sync(MockHttpSession session, String cursor) throws Exception {
        return mvc.perform(get("/api/calendar").session(session).param("month", "2030-12").param("cursor", cursor))
                .andExpect(status().isOk());
    }

    @Test
    void personalCursorTracksEditsAndDeletesAndCannotCrossAccounts() throws Exception {
        var owner = TestAccounts.surveyed(mvc, "sync-owner@example.com", "동기화", "STUDENT", "TEAM");
        var other = TestAccounts.surveyed(mvc, "sync-other@example.com", "다른회원", "STUDENT", "TEAM");
        String initial = sync(owner, "start").andExpect(jsonPath("$.reset").value(true))
                .andReturn().getResponse().getContentAsString();
        String start = JsonPath.read(initial, "$.cursor");
        long id = sharedScheduleInATeam(owner, other, "동기화 팀");
        String created = sync(owner, start).andExpect(jsonPath("$.reset").value(false))
                .andExpect(jsonPath("$.schedules.upserts[0].id").value(id))
                .andReturn().getResponse().getContentAsString();
        String cursor = JsonPath.read(created, "$.cursor");
        sync(other, cursor).andExpect(jsonPath("$.reset").value(true))
                .andExpect(jsonPath("$.schedules.deleted").isEmpty())
                .andExpect(jsonPath("$.schedules.upserts").isEmpty());
        sync(owner, cursor).andExpect(jsonPath("$.cursor").value(cursor))
                .andExpect(jsonPath("$.schedules.upserts").isEmpty());
        putSchedule(owner, id, edit("15:00", true, 0)).andExpect(status().isOk());
        sync(owner, cursor).andExpect(jsonPath("$.schedules.upserts[0].revision").value(1));
        mvc.perform(delete("/api/schedules/" + id).param("revision", "1").session(owner).header(HEADER, "fetch"))
                .andExpect(status().is2xxSuccessful());
        sync(owner, cursor).andExpect(jsonPath("$.schedules.deleted[0]").value(id))
                .andExpect(jsonPath("$.schedules.upserts").isEmpty());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 낡은 고치기 칸은 "나만 보기" 일정을 다시 공유로 되돌리지 못한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 화면이 들고 온 판 번호가 지금 판 번호와 다르면 서버는 아무것도 바꾸지 않고 409 와
    //   SCHEDULE_CHANGED 라는 표시를 돌려줘요. (CalendarService 의 lockMySchedule 메서드)
    // [왜 이 테스트가 있나요] 이 비교가 빠지면, PC 에 열어 둔 낡은 화면이 저장하는 순간 휴대폰에서 켠
    //   "나만 보기"가 꺼지고 "산부인과 진료" 같은 제목이 팀원에게 보여요. 화면에는 아무 경고도 없이
    //   일어나는 일이라 사람이 눌러 봐서는 찾기 어려워요. 이 테스트가 그 실수를 잡아요.
    // [따라가 보기]
    //   1) 팀장과 팀원을 만들고, 팀장에게 공유 일정(판 번호 0)을 하나 만들어요.
    //   2) 휴대폰 화면: 판 번호 0 으로 "나만 보기"를 켜요. 성공하고 판 번호가 1 이 돼요.
    //   3) PC 화면(낡음): 아직 판 번호 0 인 줄 알고 시각을 15:00 으로 옮겨 저장해요. 409 로 막혀요.
    //   4) 팀원과 팀장이 각각 캘린더를 읽어서, 아무것도 안 바뀌었는지 확인해요.
    //   5) 새 판 번호 1 로 다시 고치면 성공하고 판 번호가 2 가 돼요.
    // (문법) @Test 는 "이 메서드는 테스트"라는 이름표예요. 초록색 세모로 돌릴 때 이 메서드들이 실행돼요.
    @Test
    void staleEditFormCannotTurnAPrivateScheduleBackToShared() throws Exception {
        // 준비 1. 가짜 회원 두 명을 만들어요. TestAccounts.surveyed 는 가입, 로그인, 첫 설문까지 마친 회원의
        // 번호표를 돌려줘요. 뒤의 "STUDENT", "TEAM" 은 설문 답이에요. (상황 = 학생, 쓰는 방식 = 팀으로 쓰기)
        MockHttpSession owner = TestAccounts.surveyed(mvc, "rev-owner@example.com", "주인", "STUDENT", "TEAM");
        MockHttpSession teammate = TestAccounts.surveyed(mvc, "rev-mate@example.com", "팀원", "STUDENT", "TEAM");
        // 준비 2. 둘을 "판 번호 팀"에 넣고, 팀장에게 공유 일정을 하나 만들어요. id 는 그 일정 번호예요.
        long id = sharedScheduleInATeam(owner, teammate, "판 번호 팀");

        // 실행 1. 화면 2(휴대폰): 받은 판 번호 0 으로 "나만 보기"를 켜요.
        putSchedule(owner, id, edit("14:00", true, 0))
                // 판 번호가 맞으니 200(잘 됐어요)이어야 해요.
                .andExpect(status().isOk())
                // "나만 보기"가 켜졌고(true), 한 번 고쳤으니 판 번호가 1 로 올라갔어야 해요.
                .andExpect(jsonPath("$.privateToMe").value(true))
                .andExpect(jsonPath("$.revision").value(1));

        // 실행 2. 화면 1(PC, 낡음): 아직 판 번호 0 의 내용("나만 보기" 꺼짐)으로 시각만 15:00 으로 옮겨 저장해요.
        // 이 테스트에서 가장 중요한 곳이에요. 지금 판 번호는 1 인데 0 을 들고 왔어요.
        putSchedule(owner, id, edit("15:00", false, 0))
                // 409(이미 있는 것과 부딪혀요)로 막혀야 하고, 아무것도 바뀌지 않아야 해요.
                .andExpect(status().isConflict())
                // 응답의 code 칸에 "SCHEDULE_CHANGED"(일정이 그사이 바뀌었다)가 들어 있어야 해요.
                // 화면은 이 표시를 보고 그 달을 다시 받아 와요.
                .andExpect(jsonPath("$.code").value("SCHEDULE_CHANGED"));

        // 확인 1. 팀원의 눈으로 팀 캘린더(2030년 12월)를 읽어요. 팀원에게는 여전히 제목이 가려져 있어야 해요.
        // param("month", "2030-12") 는 주소 뒤에 ?month=2030-12 를 붙이는 거예요.
        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(teammate))
                // "$.members[0].schedules[0].title" 은 "members 목록의 첫 번째 사람의, 일정 목록의 첫 번째 것의
                // 제목"이에요. [0] 은 첫 번째를 뜻해요. 이 테스트는 첫 번째 사람이 일정 주인(팀장)이라고 보고 확인해요.
                // 남의 "나만 보기" 일정은 진짜 제목 대신 "비공개 일정"이라고 보여야 해요.
                .andExpect(jsonPath("$.members[0].schedules[0].title").value("비공개 일정"))
                // "나만 보기"가 여전히 켜져 있고, 시각도 15:00 으로 바뀌지 않고 14:00 그대로여야 해요.
                .andExpect(jsonPath("$.members[0].schedules[0].privateToMe").value(true))
                .andExpect(jsonPath("$.members[0].schedules[0].startTime").value("14:00"));
        // 확인 2. 팀장 자신의 캘린더도 읽어요. CalendarController 의 month 메서드가 답해요.
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(owner))
                // "나만 보기" 켜짐, 14:00, 판 번호 1 그대로예요. 막힌 저장은 판 번호도 올리지 않았어요.
                .andExpect(jsonPath("$.schedules[0].privateToMe").value(true))
                .andExpect(jsonPath("$.schedules[0].startTime").value("14:00"))
                .andExpect(jsonPath("$.schedules[0].revision").value(1));

        // 실행 3. 다시 받아 온 판 번호 1 로 고치면 돼요. 이번에는 "나만 보기"를 켠 채로 시각만 15:00 으로 옮겨요.
        putSchedule(owner, id, edit("15:00", true, 1))
                .andExpect(status().isOk())
                // 시각이 15:00 으로 바뀌었고, 판 번호는 2 가 됐어야 해요.
                .andExpect(jsonPath("$.startTime").value("15:00"))
                .andExpect(jsonPath("$.revision").value(2));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 판 번호나 "나만 보기"를 빼고 보낸 고치기는 받지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 고치기 요청에는 판 번호(revision)와 "나만 보기"(privateToMe)가 꼭 있어야 해요.
    //   하나라도 빠지면 400(보낸 내용이 잘못됐어요)이고 아무것도 바뀌지 않아요.
    //   (CalendarController 의 updateSchedule 메서드가 주방에 넘기기 전에 확인해요)
    // [왜 이 테스트가 있나요] 판 번호를 보내기 전에 만들어진 예전 화면이 아직 열려 있을 수 있어요.
    //   그런 요청을 "판 번호가 없으니 그냥 통과"로 받아 주면 위의 규칙이 통째로 뚫려요.
    //   또 "나만 보기"가 빠진 것을 "꺼짐(공유)"으로 받아 주면 비공개 일정이 모르는 사이에 공개돼요.
    //   이 테스트가 없으면 누가 그 두 확인 줄을 지워도 알아차리지 못해요.
    // [따라가 보기]
    //   1) 팀과 공유 일정을 만들고, 판 번호 0 으로 "나만 보기"를 켜요. (판 번호 1)
    //   2) 판 번호 없이 고치기를 보내요. 400 과 "화면이 오래되었습니다..." 문장이 와요.
    //   3) "나만 보기" 없이 고치기를 보내요. 400 과 "나만 보기를 켤지 끌지..." 문장이 와요.
    //   4) 팀원이 팀 캘린더를 읽어서, 제목이 여전히 가려져 있고 시각도 그대로인지 확인해요.
    @Test
    void editWithoutRevisionOrPrivateFlagIsRejected() throws Exception {
        // 준비. 위 테스트와 같은 방식으로 팀장, 팀원, 공유 일정을 만들어요. 이메일과 팀 이름만 달라요.
        MockHttpSession owner = TestAccounts.surveyed(mvc, "rev-missing@example.com", "빠짐", "STUDENT", "TEAM");
        MockHttpSession teammate = TestAccounts.surveyed(mvc, "rev-missing-mate@example.com", "팀원", "STUDENT", "TEAM");
        long id = sharedScheduleInATeam(owner, teammate, "빠짐 팀");
        // 판 번호 0 으로 "나만 보기"를 켜 둬요. 이제 이 일정은 비공개이고 판 번호는 1 이에요.
        putSchedule(owner, id, edit("14:00", true, 0)).andExpect(status().isOk());

        // 실행 1. 판 번호가 없는 고치기(예전 화면)를 보내요. JSON 에 revision 칸이 없어요.
        // 내용은 시각을 16:00 으로 옮기고 "나만 보기"를 끄는 것이에요.
        putSchedule(owner, id, "{\"date\":\"2030-12-20\",\"startTime\":\"16:00\",\"title\":\"산부인과 진료\",\"privateToMe\":false}")
                // 400(보낸 내용이 잘못됐어요)이어야 하고, 아무것도 바뀌지 않아요.
                .andExpect(status().isBadRequest())
                // 응답의 message 칸에 사용자에게 보여 줄 안내 문장이 들어 있어요. 글자 하나까지 같아야 통과해요.
                .andExpect(jsonPath("$.message").value("화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요."));
        // 실행 2. 이번에는 판 번호(1)는 맞게 보내고 "나만 보기"만 빼고 보내요.
        // 서버는 빠진 것을 "공유"로 보지 않고 400 으로 돌려보내야 해요.
        putSchedule(owner, id, "{\"date\":\"2030-12-20\",\"startTime\":\"16:00\",\"title\":\"산부인과 진료\",\"revision\":1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("나만 보기를 켤지 끌지 다시 골라 주세요."));
        // 확인. 팀원이 팀 캘린더를 읽어요. 두 요청이 모두 막혔으니 일정은 처음 그대로여야 해요.
        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(teammate))
                // 제목은 여전히 "비공개 일정"이고, 시각도 16:00 이 아니라 14:00 이에요.
                .andExpect(jsonPath("$.members[0].schedules[0].title").value("비공개 일정"))
                .andExpect(jsonPath("$.members[0].schedules[0].startTime").value("14:00"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 낡은 화면의 지우기는 막히고, 남의 일정은 지울 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 지우기도 고치기와 같은 순서로 확인해요. (CalendarService 의 deleteSchedule 메서드)
    //   - 판 번호가 지금과 다르면 409 이고 일정은 남아요.
    //   - 판 번호를 아예 안 보내면 400 이고 일정은 남아요.
    //   - 내 일정이 아니면 판 번호가 맞아도 "그런 것이 없어요"(404)로 답해요.
    //   - 내 일정이고 판 번호가 맞으면 지워지고 204(잘 됐고 돌려줄 내용은 없어요)예요.
    // [왜 이 테스트가 있나요] 지우기는 되돌릴 수 없어요. 다른 화면에서 방금 고친 일정을, 고치기 전
    //   내용만 보고 있는 낡은 화면이 지워 버리면 고친 내용이 통째로 사라져요.
    //   또 팀원이 일정 번호만 알아내서 남의 일정을 지울 수 있으면 안 돼요.
    //   403 이 아니라 404 로 답하는 까닭은, 그 번호의 일정이 있다는 사실조차 알려 주지 않으려는 거예요.
    // [따라가 보기]
    //   1) 팀과 공유 일정을 만들고, 판 번호 0 으로 한 번 고쳐요. (판 번호 1)
    //   2) 판 번호 0 으로 지우기 → 409.  3) 판 번호 없이 지우기 → 400.  4) 장부에 남아 있는지 확인.
    //   5) 팀원이 판 번호 1 로 지우기 → 404.  6) 팀장이 판 번호 1 로 지우기 → 204.  7) 장부에서 사라졌는지 확인.
    @Test
    void staleDeleteIsRejected() throws Exception {
        // 준비. 팀장, 팀원, 공유 일정을 만들어요.
        MockHttpSession owner = TestAccounts.surveyed(mvc, "rev-delete@example.com", "지움", "STUDENT", "TEAM");
        MockHttpSession teammate = TestAccounts.surveyed(mvc, "rev-delete-mate@example.com", "팀원", "STUDENT", "TEAM");
        long id = sharedScheduleInATeam(owner, teammate, "지움 팀");
        // 다른 화면에서 시각을 09:00 으로 고쳤다고 쳐요. 판 번호가 0 에서 1 이 돼요.
        putSchedule(owner, id, edit("09:00", false, 0)).andExpect(status().isOk());

        // 실행 1. 판 번호 0 을 본 낡은 화면이 지우기를 보내요. delete(주소) 는 "지워 주세요" 요청이에요.
        // param("revision", "0") 은 주소 뒤에 ?revision=0 을 붙여요. 지우기는 판 번호를 이렇게 주소에 실어요.
        mvc.perform(delete("/api/schedules/" + id).param("revision", "0").session(owner).header(HEADER, "fetch"))
                // 409 로 막혀야 하고, 일정은 남아 있어요. code 칸은 고치기 때와 같은 "SCHEDULE_CHANGED" 예요.
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEDULE_CHANGED"));
        // 실행 2. 판 번호 없이 지우기를 보내요. (판 번호를 보내기 전의 예전 화면)
        mvc.perform(delete("/api/schedules/" + id).session(owner).header(HEADER, "fetch"))
                // 400 이어야 하고, 일정은 남아 있어요.
                .andExpect(status().isBadRequest());
        // 확인 1. 창고 담당에게 직접 물어요. findById(id) 는 그 번호의 일정을 Optional(있을 수도 없을 수도
        // 있는 상자)에 담아 줘요. isPresent() 는 "상자에 들어 있어야 한다"예요. 곧 아직 지워지지 않았어야 해요.
        assertThat(scheduleRepository.findById(id)).isPresent();

        // 실행 3. 이번에는 팀원이 맞는 판 번호 1 로 팀장의 일정을 지우려 해요.
        // 남의 일정은 판 번호가 맞아도 없는 것처럼 404(그런 것이 없어요)여야 해요.
        mvc.perform(delete("/api/schedules/" + id).param("revision", "1").session(teammate).header(HEADER, "fetch"))
                .andExpect(status().isNotFound());
        // 실행 4. 주인인 팀장이 맞는 판 번호 1 로 지워요. 204(잘 됐고 돌려줄 내용은 없어요)여야 해요.
        mvc.perform(delete("/api/schedules/" + id).param("revision", "1").session(owner).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        // 확인 2. 장부를 다시 봐요. isEmpty() 는 "상자가 비어 있어야 한다"예요. 곧 정말 지워졌어야 해요.
        assertThat(scheduleRepository.findById(id)).isEmpty();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 판 번호로 두 화면이 같은 순간에 저장하면 하나만 된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 판 번호로 두 화면이 같은 순간에 저장하면, 일정 줄 잠금 때문에 차례로 처리되어
    //   하나만 저장돼요. 다른 하나는 409 로 거절돼요.
    // [왜 이 테스트가 있나요] 판 번호 비교만 있고 줄 잠금이 없으면 이런 일이 생길 수 있어요.
    //   요청 가와 나가 거의 동시에 장부를 읽어요. 둘 다 "지금 판 번호는 0, 내가 들고 온 것도 0"이라고 보고
    //   둘 다 통과해요. 그러면 뒤에 저장한 쪽이 앞의 것을 말없이 덮어써요.
    //   CalendarService 는 일정 줄을 먼저 잠그고(다른 요청은 기다림) 그 뒤에 판 번호를 비교해요.
    //   그래서 뒤에 온 요청은 앞의 요청이 끝나 판 번호가 1 이 된 뒤에 읽게 되고, 0 과 달라서 거절돼요.
    //   앞의 세 테스트는 요청을 하나씩 차례로 보내기 때문에 이 잠금이 빠져도 통과해요.
    //   잠금이 빠진 실수는 이 테스트만 잡을 수 있어요.
    // [따라가 보기] 아래를 스무 번 되풀이해요. 동시에 일어나는 문제는 한 번 해서는 안 드러날 수 있어서예요.
    //   1) 일정을 새로 하나 만들어요. (판 번호 0)
    //   2) 판 번호 0 으로 고치는 일 두 개를 준비해요. 하나는 "나만 보기" 켬, 하나는 끔이에요.
    //   3) 둘을 같은 순간에 시작시켜요.
    //   4) 하나만 저장됐고, 하나는 409 로 거절됐고, 판 번호가 정확히 1 인지 확인해요.
    // 이 테스트는 가짜 요청(mvc)을 거치지 않고 주방(calendarService)의 메서드를 직접 불러요.
    @Test
    void twoSavesFromTheSameRevisionAtOnceOnlyOneWins() throws Exception {
        // 준비. 가짜 회원 한 명을 만들어요. 이번에는 팀이 필요 없어서 설문 답이 "SOLO"(혼자 쓰기)예요.
        MockHttpSession owner = TestAccounts.surveyed(mvc, "rev-race@example.com", "동시", "STUDENT", "SOLO");
        // 주방의 메서드는 번호표가 아니라 회원 번호를 받아요. 그래서 위의 userIdOf 로 회원 번호를 알아내요.
        long userId = userIdOf(owner);
        // (문법) for (시작; 조건; 한 바퀴 뒤에 할 일) 은 되풀이예요. round 가 0 부터 19 까지, 모두 스무 바퀴 돌아요.
        for (int round = 0; round < 20; round++) {
            // 1단계. 바퀴마다 일정을 새로 만들어요. 제목은 "경합0", "경합1" ... 이에요.
            // (경합 = 여럿이 같은 것을 두고 동시에 다투는 것)
            String created = mvc.perform(post("/api/schedules").session(owner).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"date\":\"2030-11-01\",\"startTime\":\"10:00\",\"title\":\"경합" + round + "\"}"))
                    .andReturn().getResponse().getContentAsString();
            // 응답에서 방금 만든 일정의 번호를 꺼내요.
            long id = ((Number) JsonPath.read(created, "$.id")).longValue();
            // 고칠 때 넣을 제목이에요. 만들 때와 같은 제목이에요.
            String title = "경합" + round;
            // 2단계. "나중에 실행할 일"을 담을 빈 목록을 만들어요.
            // (문법) List<Callable<Object>> 의 < > 는 상자에 무엇을 담는지 적는 표시예요.
            //        이것은 "결과를 돌려주는 일들의 목록"이에요.
            List<Callable<Object>> jobs = new ArrayList<>();
            // (문법) for (하나 : 묶음) 은 묶음에서 하나씩 꺼내며 되풀이해요.
            //        여기서는 privateToMe 가 한 번은 true, 한 번은 false 가 돼요. 곧 두 바퀴예요.
            for (boolean privateToMe : new boolean[] { true, false }) {
                // (문법) () -> ... 는 람다예요. 이름 없이 짧게 쓴 메서드예요.
                //        지금 실행하지 않고 "이런 일을 해라"라고 적어서 목록에 넣어 두기만 해요.
                // 넣어 두는 일: 주방의 updateSchedule 을 부른다. 차례대로 회원 번호, 일정 번호,
                // 화면이 받은 판 번호 0 (0L 의 L 은 큰 정수라는 표시), 고칠 내용이에요. 두 일 모두 판 번호 0 을 들고 가요.
                jobs.add(() -> calendarService.updateSchedule(userId, id, 0L,
                        // 고칠 내용(ScheduleInput): 날짜 2030년 11월 1일, 시작 10:00, 끝나는 시각 없음(null),
                        // 제목, 알림 없음(null), 그리고 "나만 보기" 값이에요. 두 일은 "나만 보기" 값만 서로 달라요.
                        new CalendarService.ScheduleInput(java.time.LocalDate.of(2030, 11, 1),
                                java.time.LocalTime.of(10, 0), null, title, null, privateToMe)));
            }

            // 3단계. Together.run 이 두 일을 같은 순간에 시작시키고, 둘 다 끝나면 결과를 목록으로 돌려줘요.
            // 결과는 일마다 하나씩이에요. 잘 끝났으면 고쳐진 일정(Schedule)이,
            // 예외(문제가 생겼다는 신호)가 났으면 그 예외가 그대로 들어 있어요.
            List<Object> results = Together.run(jobs);

            // 4단계. 결과를 세요. results.stream() 은 결과를 하나씩 흘려보내요. filter 는 조건에 맞는 것만 남겨요.
            // (문법) r instanceof Schedule 은 "r 이 일정(Schedule)인가"예요. count() 는 남은 개수를 세요.
            // saved = 저장에 성공한 일의 개수예요.
            long saved = results.stream().filter(r -> r instanceof Schedule).count();
            // refused = 409 로 거절된 일의 개수예요.
            // (문법) r instanceof CalendarRuleException e 는 "r 이 일정 규칙 예외인가"를 보고, 맞으면 e 라는 이름으로
            //        꺼내 써요. && 는 "그리고"예요. 양쪽이 모두 맞아야 전체가 맞아요.
            long refused = results.stream().filter(r -> r instanceof CalendarRuleException e
                    // e.getStatus().value() 는 그 예외에 적힌 상태 코드 숫자예요. 409 인 것만 세요.
                    && e.getStatus().value() == 409).count();
            // 확인 1. 저장된 것은 정확히 하나여야 해요.
            // .as("round %d %s", round, results) 는 실패했을 때 보여 줄 메모예요. 몇 번째 바퀴였는지와 결과를 적어 줘요.
            assertThat(saved).as("round %d %s", round, results).isEqualTo(1);
            // 확인 2. 409 로 거절된 것도 정확히 하나여야 해요.
            assertThat(refused).as("round %d %s", round, results).isEqualTo(1);
            // 확인 3. 장부에서 그 일정을 꺼내 판 번호를 봐요. 한 번만 고쳐졌으니 2 가 아니라 1 이어야 해요.
            // orElseThrow() 는 상자(Optional)에서 값을 꺼내요. 비어 있으면 예외를 던져서 테스트가 실패해요.
            assertThat(scheduleRepository.findById(id).orElseThrow().getRevision()).isEqualTo(1);
        }
    }

}
