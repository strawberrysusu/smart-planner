// ====================================================================================
// 이 파일 한눈에 보기: ApiCacheHeaderTests.java
// ====================================================================================
// [한마디로]
// 서버가 /api 로 시작하는 주소의 답마다 "브라우저야, 이 답은 저장해 두지 마"라는 머리글
// (Cache-Control: no-store)을 붙이는지 확인하는 테스트예요. 식당으로 치면, 손님에게 내주는
// 영수증마다 "보고 나서 버려 주세요" 도장이 빠짐없이 찍혀 있는지 점검하는 거예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [왜 필요한가요]
// 브라우저는 받은 답을 컴퓨터 디스크에 저장해 두었다가 다시 쓰기도 해요. 이것을 캐시라고 해요.
// 내 일정(나만 보기로 해 둔 제목까지), 이메일, 팀원 일정 같은 API 의 답에 예전에는
// Cache-Control 머리글이 없었어요. 그래서 학원 PC 처럼 여럿이 쓰는 컴퓨터에서는, 로그아웃한
// 뒤에도 그 내용이 브라우저의 캐시 파일에 남을 수 있었어요. (독립 리뷰 A8·D14)
// 지금은 SecurityHeadersFilter 가 모든 /api 답에 no-store 를 붙여요.
// 이 파일은 그 약속이 깨지지 않게 지켜요.
//
// [이 파일이 확인하는 것]
// - 달력, 내 정보, 설정처럼 잘 처리된 답(200)에 no-store 가 붙어요.
// - 팀이 없어서 404 가 나온 답에도 붙어요.
// - 로그인하지 않아서 문지기가 돌려보낸 답(401)에도 붙어요.
// - 로그인(POST)의 답에도 붙어요.
//
// [사이트에서 언제 실행되나요]
// 테스트는 사이트에서 실행되지 않아요. 개발자가 IntelliJ 에서 직접 돌려요.
// 테스트가 확인하는 SecurityHeadersFilter 는 서버로 오는 요청마다 실행돼요.
//
// [앞뒤로 이어지는 파일]
// 이 테스트 → MockMvc(가짜 요청 도구) → SecurityHeadersFilter(머리글을 붙이는 곳)
// → WebConfig 가 세워 둔 문지기들 → 컨트롤러(CalendarController, AuthController,
// SettingsController, TeamController, NotificationController).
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
// - 브라우저: 크롬처럼 사이트 화면을 보여 주는 프로그램이에요. 서버에 요청을 보내는 쪽이에요.
// - 응답(response): 서버가 브라우저에 돌려주는 답이에요.
// - API: 화면과 서버가 주고받기로 약속한 주소와 양식의 묶음이에요.
// - 머리글(헤더): 요청이나 응답의 맨 위에 "이름: 값" 꼴로 붙이는 덧붙임 쪽지예요.
// - 캐시: 브라우저가 받은 답을 디스크에 저장해 두었다가 다시 쓰는 것이에요.
// - Cache-Control: 답을 저장해도 되는지, 얼마나 오래 써도 되는지 브라우저에 알리는 머리글이에요.
// - no-store: Cache-Control 에 적는 값이에요. "이 답은 어디에도 저장하지 마"라는 뜻이에요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 잘 됐는지 안 됐는지를 번호로 알려 줘요.
//   여기서는 200(잘 됐어요), 401(로그인이 필요해요), 404(그런 것이 없어요)가 나와요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 인터셉터: 요청이 컨트롤러에 닿기 전에 먼저 살펴보는 문지기예요.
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
// - header: 응답에 붙은 머리글을 확인하는 도구 (위의 HEADER 와 이름은 비슷하지만 다른 것)
// - status: 응답의 상태 코드를 확인하는 도구
import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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

// - TestAccounts: 테스트에서 "가입하고 로그인한 사람"을 빠르게 만들어 주는 우리 도우미
import com.planner.support.TestAccounts;

// 독립 리뷰 A8·D14 에서 나온 문제를 테스트로 옮긴 클래스예요.
// - 문제: 내 일정(나만 보기 제목까지), 이메일, 팀원 일정 같은 API 의 답에 Cache-Control 이
//   없었어요. 그래서 여럿이 쓰는 PC 에서 브라우저가 디스크 캐시에 남겨 둘 수 있었어요.
// - 고친 것: 모든 /api 답에 no-store 를 붙여요.
//
// 클래스 위의 이름표(어노테이션) 세 개는 이런 뜻이에요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
//   머리글을 붙이는 SecurityHeadersFilter 와 문지기, 컨트롤러가 실제와 같이 다 준비돼요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
//   그래서 테스트가 만든 회원은 진짜 장부에 남지 않아요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ApiCacheHeaderTests {

    // 가짜 요청을 보내는 도구(MockMvc)를 담는 칸이에요.
    // @Autowired 가 붙어 있어서, 우리가 new 로 만들지 않아도 스프링이 넣어 줘요.
    @Autowired
    private MockMvc mvc;

    // ------------------------------------------------------------------------------
    // 테스트: 모든 /api 답에 "저장하지 마(no-store)"가 붙는다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    //   /api 로 시작하는 주소의 답에는, 잘 됐든(200) 안 됐든(404, 401) 언제나
    //   Cache-Control: no-store 머리글이 붙어요.
    // [왜 이 테스트가 있나요]
    //   이 머리글은 화면에 보이지 않아요. 빠져도 사이트는 똑같이 잘 돌아가서, 사람이 눌러
    //   보는 것으로는 알아챌 수 없어요. 이 테스트가 없으면 누가 SecurityHeadersFilter 의
    //   그 줄을 지우거나 조건을 잘못 고쳐도 모르고 지나가요. 그러면 여럿이 쓰는 PC 의 캐시
    //   파일에 남의 일정과 이메일이 다시 남게 돼요.
    //   또 "잘 된 답에만 붙이는" 식으로 바뀌어서 오류 답(404, 401)에서 빠지는 실수도 잡아요.
    // [따라가 보기]
    //   1) 회원 한 명을 가입, 로그인, 설문까지 마친 상태로 만들어요.
    //   2) 달력, 내 정보, 설정을 요청하고 답마다 no-store 가 있는지 봐요.
    //   3) 팀이 없는 회원으로 팀 달력을 요청해요. 404 가 나오지만 no-store 는 있어야 해요.
    //   4) 로그인하지 않고 알림을 요청해요. 401 이 나오지만 no-store 는 있어야 해요.
    //   5) 로그인 요청을 보내요. 그 답에도 no-store 가 있어야 해요.
    // (문법) throws Exception 은 "이 안에서 문제가 생기면 부른 쪽에 그대로 알린다"는 뜻이에요.
    @Test
    void everyApiAnswerSaysNoStore() throws Exception {
        // 준비. 회원 한 명을 가입, 로그인, 설문까지 마친 상태로 만들어요.
        // session 은 이 회원의 로그인 번호표예요. "STUDENT" 와 "SOLO" 는 설문에 넣는 답이에요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "cache-me@example.com", "캐시", "STUDENT", "SOLO");

        // 실행과 확인 1. 내 달력(2030년 12월)을 요청해요.
        // mvc.perform(...) 은 가짜 요청을 한 번 보내는 줄이에요.
        // .param("month", "2030-12") 는 주소 뒤에 ?month=2030-12 를 붙이는 것과 같고,
        // .session(session) 은 로그인 번호표를 붙여요.
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(session))
                // .andExpect(...) 는 "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패해요.
                // 먼저 200(잘 됐다는 뜻의 응답 번호)인지 봐요.
                .andExpect(status().isOk())
                // 응답의 Cache-Control 머리글 값이 정확히 "no-store" 인지 봐요.
                .andExpect(header().string("Cache-Control", "no-store"));
        // 실행과 확인 2. "지금 누구인가요"(내 정보)의 답에도 붙는지 봐요. 이메일이 담기는 답이에요.
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(header().string("Cache-Control", "no-store"));
        // 실행과 확인 3. 설정을 보여 달라는 요청의 답에도 붙는지 봐요.
        mvc.perform(get("/api/settings").session(session).headers(settingsHeaders(mvc, session)))
                .andExpect(header().string("Cache-Control", "no-store"));
        // 실행과 확인 4. 팀 달력을 요청해요. 이 회원은 팀이 없어요.
        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(session))
                // 그래서 TeamController 가 404(그런 것이 없다는 뜻의 응답 번호)를 돌려줘요.
                .andExpect(status().isNotFound())
                // 잘 안 된 답이어도 no-store 는 붙어 있어야 해요.
                .andExpect(header().string("Cache-Control", "no-store"));
        // 실행과 확인 5. 문지기가 돌려보낸 답과 로그인 답에도 붙어야 해요.
        // 먼저 문지기 쪽이에요. 번호표(.session) 없이 알림을 요청해요.
        mvc.perform(get("/api/notifications"))
                // 로그인을 확인하는 문지기가 401(로그인이 필요하다는 뜻의 응답 번호)로 돌려보내요.
                .andExpect(status().isUnauthorized())
                // 컨트롤러까지 가지 못한 답에도 no-store 가 붙어 있어야 해요.
                // SecurityHeadersFilter 가 문지기보다 먼저 머리글을 붙여 두기 때문에 그렇게 돼요.
                .andExpect(header().string("Cache-Control", "no-store"));
        // 다음은 로그인 답이에요. 위에서 만든 회원의 이메일과 비밀번호로 로그인 요청을 보내요.
        // .header(HEADER, "fetch") 는 우리 화면이 보냈다는 표시예요. POST 에는 이것이 있어야
        // 첫 번째 문지기를 지나가요. contentType 은 보내는 내용이 JSON 이라고 알리는 부분이에요.
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        // 실어 보내는 JSON 이에요. 비밀번호는 TestAccounts 가 가입할 때 쓴 값과 같아요.
                        // (문법) 글자 안에 큰따옴표를 넣으려면 앞에 꺾인 빗금을 붙여요.
                        .content("{\"email\":\"cache-me@example.com\",\"password\":\"plan-test-77\"}"))
                // 로그인이 잘 돼서 200 이 나오는지 봐요.
                .andExpect(status().isOk())
                // GET 이 아닌 POST 의 답에도 no-store 가 붙어 있는지 봐요.
                .andExpect(header().string("Cache-Control", "no-store"));
    }

}
