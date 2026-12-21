// ====================================================================================
// 이 파일 한눈에 보기: AccountMatchApiTests.java
// ====================================================================================
// [한마디로]
// "화면에 보이는 계정"과 "지금 로그인된 계정"이 엇갈렸을 때 서버가 그 요청을 받지 않는지
// 확인하는 테스트예요. 식당으로 치면, 손님이 든 번호표는 베타 것인데 주문서에는
// "알파의 주문"이라고 적혀 있을 때, 입구 직원이 주문을 받지 않고 돌려보내는지 점검하는 거예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [왜 필요한가요]
// 같은 브라우저의 탭들은 로그인 쿠키(번호표)를 같이 써요. 그래서 이런 일이 생길 수 있어요.
//   1) 탭 A 에서 알파로 로그인해서 알파의 달력을 보고 있어요.
//   2) 탭 B 에서 로그아웃하고 베타로 로그인해요. 쿠키는 이제 베타의 것이에요.
//   3) 탭 A 의 화면은 아직 알파의 달력을 그대로 보여 줘요.
//   4) 탭 A 에서 "일정 추가"를 누르면, 쿠키가 베타 것이라 베타의 달력에 저장될 수 있어요.
// 이 일을 막는 장치가 AccountMatchInterceptor(세 번째 문지기)예요. 이 파일은 그 문지기가
// 제대로 서 있는지 확인해요. (Codex 재현 1번에서 나온 문제예요.)
//
// [이 파일이 확인하는 것]
// - 예전 계정 화면(탭 A)에서 보낸 "일정 추가"는 409 로 거절되고, 아무것도 저장되지 않아요.
// - 예전 계정 화면에서 보낸 "달력 보여 주세요"도 409 로 거절돼요.
// - 화면의 회원 번호가 지금 로그인된 회원과 같으면 평소처럼 돼요.
// - 회원 번호 머리글이 아예 없는 요청도 평소처럼 돼요.
// - 회원 번호 자리에 숫자가 아닌 이상한 값이 와도 409 로 거절돼요.
// - "지금 누구인가요"를 묻는 주소(/api/auth/me)는 머리글이 달라도 답해 줘요.
// - 예전 계정 화면의 로그아웃이 새 계정을 로그아웃시키지 않아요.
// - 로그인하지 않았으면 머리글이 있어도 401 이 먼저 나와요.
//
// [사이트에서 언제 실행되나요]
// 테스트는 사이트에서 실행되지 않아요. 개발자가 IntelliJ 에서 직접 돌려요.
// 다만 테스트가 흉내 내는 상황은 사이트에서 실제로 생겨요. 화면 코드(frontend/src/api.ts)는
// 로그인한 뒤의 요청에 X-Planner-User 머리글로 "이 화면은 몇 번 회원의 화면"인지 적어 보내요.
// 서버가 409 와 ACCOUNT_CHANGED 를 돌려주면, 화면(App.tsx)은 지금 누구인지 다시 물어보고
// 화면을 새로 그려요.
//
// [앞뒤로 이어지는 파일]
// 이 테스트 → MockMvc(가짜 요청 도구) → WebConfig 가 세워 둔 문지기 세 명
// (CsrfHeaderInterceptor → LoginCheckInterceptor → AccountMatchInterceptor) → 컨트롤러
// (AuthController, CalendarController 등).
// 테스트 계정을 만들 때는 같은 테스트 폴더의 TestAccounts 를 써요.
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
// - 머리글(헤더): 요청이나 응답의 맨 위에 "이름: 값" 꼴로 붙이는 덧붙임 쪽지예요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 인터셉터: 요청이 컨트롤러에 닿기 전에 먼저 살펴보는 문지기예요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 잘 됐는지 안 됐는지를 번호로 알려 줘요.
//   여기서는 200(잘 됐어요), 201(새로 만들었어요), 401(로그인이 필요해요),
//   409(이미 있는 것과 부딪혀요)가 나와요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을 짝지어 적어요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - GET / POST: 요청의 종류예요. GET 은 "보여 주세요", POST 는 "새로 만들거나 처리해 주세요"예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.config 폴더(패키지)에 속해요. 문지기와 공통 설정을 모아 둔 곳이고,
// 테스트 파일도 확인할 코드와 같은 이름의 폴더에 둬요.
package com.planner.config;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// (문법) import static 은 "클래스 이름을 앞에 붙이지 않고 이름만으로 쓰겠다"는 뜻이에요.
//        그래서 아래에서 MockMvcRequestBuilders.get(...) 대신 get(...) 이라고만 써요.
// - HEADER: TestAccounts 에 적어 둔 글자 "X-Requested-With". 우리 화면이 보냈다는 표시의 이름
// - get, post: "GET 요청", "POST 요청"을 만드는 도구
// - jsonPath: 응답으로 온 JSON 에서 원하는 칸 하나를 집어서 확인하는 도구
// - status: 응답의 상태 코드를 확인하는 도구
import static com.planner.support.TestAccounts.HEADER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// - Test: "이 메서드는 테스트"라는 이름표(@Test)
// - Autowired: "이 칸은 스프링이 채워 달라"는 이름표(@Autowired)
// - AutoConfigureTestDatabase, SpringBootTest, AutoConfigureMockMvc: 테스트 준비용 이름표 세 개
//   (아래 클래스 위에서 하나씩 풀어요)
// - MediaType: "보내는 내용이 JSON 이다" 같은 내용 종류의 이름을 모아 둔 목록
// - MockHttpSession: 테스트용 가짜 세션(로그인 번호표)
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

// - JsonPath: JSON 글자에서 칸 하나의 값을 꺼내 오는 도구 (위의 jsonPath 는 "확인", 이것은 "꺼내기")
// - TestAccounts: 테스트에서 "가입하고 로그인한 사람"을 빠르게 만들어 주는 우리 도우미
import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

// Codex 재현 1번을 테스트로 옮긴 클래스예요. 상황은 이래요.
// - 탭 A 는 Alpha(알파)의 화면이에요.
// - 같은 브라우저의 탭 B 에서 로그아웃하고 Beta(베타)로 로그인했어요.
// - 그래서 쿠키(세션)는 Beta 의 것이에요.
// - 탭 A 의 화면은 "나는 Alpha(회원 번호)의 화면"이라는 머리글을 붙여서 요청을 보내요.
// 이때 서버가 요청을 받지 않아야 해요.
//
// 클래스 위의 이름표(어노테이션) 세 개는 이런 뜻이에요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
//   문지기, 컨트롤러, 서비스가 실제와 같이 다 준비돼요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
//   그래서 테스트가 만든 회원과 일정은 진짜 장부에 남지 않아요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class AccountMatchApiTests {

    // 화면이 "나는 몇 번 회원의 화면"이라고 적어 보내는 머리글의 이름이에요.
    // 값은 AccountMatchInterceptor 에 적힌 "X-Planner-User" 예요.
    // 글자를 여기에 다시 적지 않고 문지기 쪽 것을 가져다 써요. 이름이 바뀌어도 함께 바뀌게요.
    // (문법) private static final 은 "이 클래스 안에서만 쓰고, 한 번 정하면 못 바꾸는 값"이에요.
    private static final String SCREEN_USER = AccountMatchInterceptor.HEADER;

    // 가짜 요청을 보내는 도구(MockMvc)를 담는 칸이에요.
    // @Autowired 가 붙어 있어서, 우리가 new 로 만들지 않아도 스프링이 넣어 줘요.
    @Autowired
    private MockMvc mvc;

    // ------------------------------------------------------------------------------
    // userIdOf: 이 세션으로 로그인한 회원의 번호 알아내기 (테스트용 도우미)
    // ------------------------------------------------------------------------------
    // [하는 일] 서버에 "지금 누구인가요"(GET /api/auth/me)를 물어보고, 답에서 회원 번호를 꺼내요.
    // [언제 불리나요] 아래 테스트들이 알파, 베타의 회원 번호가 필요할 때 불러요.
    // [받는 것] session = 로그인된 가짜 세션(번호표)
    // [돌려주는 것] 그 회원의 번호 (예: 1, 2 같은 숫자)
    // (문법) throws Exception 은 "이 안에서 문제가 생기면 부른 쪽에 그대로 알린다"는 뜻이에요.
    private long userIdOf(MockHttpSession session) throws Exception {
        // mvc.perform(...) 은 가짜 요청을 한 번 보내는 줄이에요.
        // get("/api/auth/me") 는 그 주소로 가는 GET 요청이고, .session(session) 은 번호표를 붙여요.
        // andReturn() 부터는 돌아온 응답의 내용을 글자로 꺼내는 부분이에요.
        // body 에는 {"id":1,"nickname":"알파", ...} 같은 JSON 글자가 담겨요.
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        // JSON 글자에서 id 칸의 값을 꺼내요. "$.id" 의 $ 는 JSON 전체, .id 는 그 안의 id 칸이에요.
        // 꺼낸 값을 숫자(Number)로 보고, long(큰 정수)으로 바꿔서 돌려줘요.
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // schedule: 일정 추가 요청에 실어 보낼 JSON 글자 만들기 (테스트용 도우미)
    // ------------------------------------------------------------------------------
    // [하는 일] 제목만 바꿔 가며 쓸 수 있게, 일정 한 개의 JSON 글자를 만들어요.
    // [받는 것] title = 일정 제목 (예: "탭 A 에서 넣음")
    // [돌려주는 것] {"date":"2026-12-09","startTime":"09:00","title":"탭 A 에서 넣음"} 같은 글자
    private String schedule(String title) {
        // 날짜는 2026-12-09, 시작 시각은 09:00 로 정해 두고 제목만 끼워 넣어요.
        // (문법) 글자 안에 큰따옴표를 넣으려면 앞에 꺾인 빗금을 붙여요. + 는 글자를 이어 붙여요.
        return "{\"date\":\"2026-12-09\",\"startTime\":\"09:00\",\"title\":\"" + title + "\"}";
    }

    // ------------------------------------------------------------------------------
    // 테스트: 예전 계정 화면에서 보낸 쓰기는 거절되고, 아무것도 저장되지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    //   화면이 적어 보낸 회원 번호가 지금 로그인된 회원 번호와 다르면, 서버는 409 와
    //   ACCOUNT_CHANGED 라는 이름을 돌려주고 아무 일도 하지 않아요. 번호가 같거나 머리글이
    //   없으면 평소처럼 처리해요.
    // [왜 이 테스트가 있나요]
    //   이 테스트가 없으면, 누가 WebConfig 에서 세 번째 문지기를 빼거나 문지기의 비교를 잘못
    //   고쳐도 알아채지 못해요. 그러면 알파의 화면에서 넣은 일정이 베타의 달력에 조용히
    //   저장돼요. 반대로 문지기를 너무 세게 고쳐서 정상 요청까지 막는 실수도 여기서 잡혀요.
    // [따라가 보기]
    //   1) 알파와 베타를 가입시키고 각자의 회원 번호를 알아 둬요.
    //   2) 베타의 번호표 + "알파의 화면" 머리글로 일정을 추가해요. 409 가 나와야 해요.
    //   3) 베타의 달력을 열어서 일정이 0개인지 봐요.
    //   4) 같은 엇갈림으로 달력 읽기를 해 봐요. 이것도 409 여야 해요.
    //   5) 번호가 맞는 요청과 머리글이 없는 요청은 201 로 저장돼야 해요.
    //   6) 머리글에 "abc" 를 넣으면 409 여야 해요.
    @Test
    void writeFromTheOldAccountsScreenIsRejectedAndNothingIsSaved() throws Exception {
        // 준비 1. 알파를 가입, 로그인, 설문까지 마친 상태로 만들어요. alpha 는 알파의 번호표예요.
        // "STUDENT" 와 "SOLO" 는 설문에 넣는 답(상황, 쓰는 방식)이에요.
        MockHttpSession alpha = TestAccounts.surveyed(mvc, "match-alpha@example.com", "알파", "STUDENT", "SOLO");
        // 알파의 회원 번호를 알아 둬요. 나중에 "알파의 화면"이라고 적어 보낼 때 써요.
        long alphaId = userIdOf(alpha);
        // 준비 2. 같은 브라우저에서 Beta 로 다시 로그인했다고 쳐요.
        // 실제 브라우저라면 쿠키가 Beta 의 세션으로 바뀐 상태예요. 그래서 아래 요청은 모두
        // beta 번호표로 보내요.
        MockHttpSession beta = TestAccounts.surveyed(mvc, "match-beta@example.com", "베타", "STUDENT", "SOLO");
        // 베타의 회원 번호도 알아 둬요. "번호가 맞는 경우"를 확인할 때 써요.
        long betaId = userIdOf(beta);

        // 실행과 확인 1. 탭 A(Alpha 화면)에서 일정 추가를 눌렀을 때예요.
        // 409(이미 있는 것과 부딪힌다는 뜻의 응답 번호)가 나오고, Beta 에게 저장되지 않아야 해요.
        // - post("/api/schedules"): 일정을 새로 만들어 달라는 POST 요청
        // - .session(beta): 번호표는 베타의 것
        // - .header(HEADER, "fetch"): 우리 화면이 보냈다는 표시. 없으면 첫 번째 문지기가 막아요
        // - .header(SCREEN_USER, alphaId): "이 화면은 알파의 화면"이라는 머리글
        mvc.perform(post("/api/schedules").session(beta).header(HEADER, "fetch").header(SCREEN_USER, alphaId)
                        // 보내는 내용이 JSON 이라고 알리고, 일정 한 개의 JSON 글자를 실어요.
                        .contentType(MediaType.APPLICATION_JSON).content(schedule("탭 A 에서 넣음")))
                // .andExpect(...) 는 "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패해요.
                // 여기서는 상태 코드가 409(isConflict)인지 봐요.
                .andExpect(status().isConflict())
                // 응답 JSON 의 code 칸이 "ACCOUNT_CHANGED" 인지 봐요.
                // 화면은 이 이름을 보고 "계정이 바뀐 409"와 다른 409 를 구별해요.
                .andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"))
                // 응답 JSON 의 message 칸에 사람이 읽을 안내 문장이 그대로 들어 있는지 봐요.
                .andExpect(jsonPath("$.message").value("다른 탭에서 계정이 바뀌었습니다. 화면을 다시 불러옵니다."));
        // 정말 저장되지 않았는지 베타의 2026년 12월 달력을 열어 봐요.
        // .param("month", "2026-12") 는 주소 뒤에 ?month=2026-12 를 붙이는 것과 같아요.
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(beta))
                // 달력 답의 schedules(일정 목록) 길이가 0 이어야 해요. 409 만 주고 몰래 저장하면 여기서 걸려요.
                .andExpect(jsonPath("$.schedules.length()").value(0));

        // 실행과 확인 2. 읽기도 막아요.
        // 탭 A 가 "Alpha" 라고 적힌 화면에 Beta 의 달력을 그리지 않게 하려는 거예요.
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(beta).header(SCREEN_USER, alphaId))
                .andExpect(status().isConflict());

        // 실행과 확인 3. 번호가 맞으면(탭 B, 베타의 화면) 그대로 돼요.
        // 머리글에 베타의 번호를 적어 보내면 201(새로 만들었다는 뜻의 응답 번호)이 나와야 해요.
        mvc.perform(post("/api/schedules").session(beta).header(HEADER, "fetch").header(SCREEN_USER, betaId)
                        .contentType(MediaType.APPLICATION_JSON).content(schedule("탭 B 에서 넣음")))
                .andExpect(status().isCreated());
        // 회원 번호 머리글이 아예 없는 요청(자동 테스트, curl 같은 도구로 보낸 요청)도 그대로 돼요.
        // 이 문지기는 남을 막는 보안 장치가 아니라, 우리 화면이 엇갈린 계정에 쓰지 않게 하는
        // 장치이기 때문이에요. (AccountMatchInterceptor 맨 위 설명에 적혀 있어요.)
        mvc.perform(post("/api/schedules").session(beta).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(schedule("머리글 없이")))
                .andExpect(status().isCreated());

        // 실행과 확인 4. 이상한 값도 "다른 계정"으로 봐요.
        // 문지기는 머리글 글자와 회원 번호 글자가 똑같은지만 봐요. "abc" 는 어떤 번호와도 같지
        // 않으니 409 가 나와야 해요. 서버가 고장(500) 나지 않는다는 것도 함께 확인돼요.
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(beta).header(SCREEN_USER, "abc"))
                .andExpect(status().isConflict());
    }

    // ------------------------------------------------------------------------------
    // 테스트: "지금 누구인가요"는 언제나 답하고, 예전 화면의 로그아웃은 새 계정을 건드리지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    //   1) GET /api/auth/me 는 화면의 회원 번호 머리글이 달라도 지금 로그인된 회원을 알려 줘요.
    //   2) 예전 계정 화면에서 누른 로그아웃은 409 로 거절되고, 새 계정의 로그인은 그대로 남아요.
    // [왜 이 테스트가 있나요]
    //   화면은 409 를 받으면 /api/auth/me 로 "지금 누구인지"를 다시 물어서 화면을 맞춰요.
    //   그런데 이 주소까지 문지기가 막으면, 다시 맞출 길이 없어서 화면이 계속 409 만 받아요.
    //   WebConfig 는 그래서 세 번째 문지기가 살피는 주소에서 /api/auth/me 를 빼 뒀어요.
    //   누가 그 줄을 지우면 이 테스트가 빨간색이 돼요.
    //   또 로그아웃이 문지기를 그냥 통과하면, 알파의 화면에서 누른 로그아웃이 다른 탭의
    //   베타를 로그아웃시켜요. 그 실수도 여기서 잡혀요.
    // [따라가 보기]
    //   1) 알파와 베타를 만들고 알파의 번호를 알아 둬요.
    //   2) 베타 번호표 + "알파의 화면" 머리글로 /api/auth/me 를 불러요. 200 과 "베타2" 가 나와요.
    //   3) 같은 엇갈림으로 로그아웃을 보내요. 409 가 나와요.
    //   4) 베타 번호표로 /api/auth/me 를 다시 불러요. 200 이면 아직 로그인된 거예요.
    @Test
    void meAnswersWhoIsLoggedInNowAndLogoutFromTheOldScreenKeepsTheNewSession() throws Exception {
        // 준비. 위 테스트와 같은 방식으로 알파와 베타를 만들어요.
        // 이메일과 닉네임을 위 테스트와 다르게 한 것은, 같은 임시 DB 에서 겹치지 않게 하려는 거예요.
        MockHttpSession alpha = TestAccounts.surveyed(mvc, "match-me-a@example.com", "알파2", "STUDENT", "SOLO");
        // "알파의 화면"이라고 적어 보낼 알파의 회원 번호예요.
        long alphaId = userIdOf(alpha);
        // 지금 브라우저에 로그인된 계정은 베타예요.
        MockHttpSession beta = TestAccounts.surveyed(mvc, "match-me-b@example.com", "베타2", "STUDENT", "SOLO");

        // 실행과 확인 1. 화면이 다시 맞출 때 부르는 주소는 머리글과 상관없이 지금 회원을 알려 줘요.
        // 번호표는 베타, 머리글은 알파로 엇갈리게 보내요.
        mvc.perform(get("/api/auth/me").session(beta).header(SCREEN_USER, alphaId))
                // 200(잘 됐다는 뜻의 응답 번호)이 나와야 해요. 409 가 아니에요.
                .andExpect(status().isOk())
                // 답의 nickname 칸이 머리글의 알파가 아니라, 번호표 주인인 "베타2" 여야 해요.
                .andExpect(jsonPath("$.nickname").value("베타2"));

        // 실행과 확인 2. 탭 A(Alpha 화면)의 로그아웃이 Beta 를 로그아웃시키지 않아요.
        // 로그아웃은 POST 라서 우리 화면 표시(HEADER)도 함께 붙여요.
        mvc.perform(post("/api/auth/logout").session(beta).header(HEADER, "fetch").header(SCREEN_USER, alphaId))
                // 문지기가 409 로 돌려보내고, 이름은 ACCOUNT_CHANGED 여야 해요.
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        // 베타의 번호표가 아직 살아 있는지 확인해요.
        // 로그아웃이 실제로 됐다면 여기서 401(로그인이 필요하다는 뜻의 응답 번호)이 나와요.
        mvc.perform(get("/api/auth/me").session(beta))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 로그인 확인이 계정 맞춤 확인보다 먼저다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    //   로그인하지 않은 요청은 회원 번호 머리글이 있어도 409 가 아니라 401 을 받아요.
    // [왜 이 테스트가 있나요]
    //   WebConfig 는 문지기를 1번(우리 화면 표시), 2번(로그인), 3번(계정 맞춤) 순서로 세워요.
    //   누가 순서를 바꿔서 3번이 2번보다 먼저 서면, 로그인이 풀린 사람이 401 대신 409 를 받아요.
    //   그러면 화면은 로그인 화면으로 가지 못하고 "계정이 바뀌었다"고 잘못 알게 돼요.
    //   이 테스트는 그 순서가 뒤바뀌는 실수를 잡아요.
    // [따라가 보기]
    //   1) 번호표 없이(.session 없이) 머리글만 붙여서 달력을 요청해요.
    //   2) 401 이 나오는지 봐요.
    @Test
    void loginCheckComesFirst() throws Exception {
        // 로그인하지 않았으면 머리글이 있어도 401 이에요. 로그인 화면으로 가야 하기 때문이에요.
        // 번호표(.session)를 붙이지 않았고, 머리글에는 아무 번호나 "1" 을 적었어요.
        mvc.perform(get("/api/calendar").param("month", "2026-12").header(SCREEN_USER, "1"))
                // 401(isUnauthorized)인지 확인해요. 두 번째 문지기 LoginCheckInterceptor 가 주는 답이에요.
                .andExpect(status().isUnauthorized());
    }

}
