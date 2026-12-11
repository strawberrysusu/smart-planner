// ====================================================================================
// 이 파일 한눈에 보기: AuthApiTests.java
// ====================================================================================
// [한마디로]
// 회원가입, 로그인, "지금 누가 로그인했나요" 묻기, 로그아웃이 약속대로 움직이는지
// 자동으로 확인하는 테스트 파일이에요.
// 식당으로 치면, 문을 열기 전에 가짜 손님을 보내 보는 점검표예요. "회원이 아닌 손님은
// 입구에서 막히는지", "회원 등록을 하고 번호표를 받아서 들어갈 수 있는지"를 하나씩 봐요.
// 이 파일의 코드는 실제 사이트에서는 한 줄도 실행되지 않아요. 점검할 때만 실행돼요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
// 사람이 사이트를 켜고 가입, 로그인, 로그아웃을 손으로 눌러 보려면 매번 몇 분이 걸려요.
// 테스트는 같은 확인을 대신 해 주고, 빠뜨리지도 않아요.
//
// [왜 필요한가요]
// 로그인은 달력, 팀, 알림 같은 다른 기능이 모두 기대고 있는 바닥이에요.
// 누가 코드를 고치다가 실수로 "로그인하지 않은 사람도 통과"하게 만들어도 화면에서는
// 티가 나지 않아요. 평소처럼 로그인해서 쓰는 사람에게는 모든 것이 그대로 보이기 때문이에요.
// 이 파일이 있으면 그런 실수를 하는 순간 빨간색이 떠서 바로 알 수 있어요.
// 그래서 코드를 고친 뒤에는 이 테스트를 돌려 보고, 초록색이면 안심하고 올리면 돼요.
//
// [이 파일이 확인하는 것]
// 테스트는 다섯 개예요. 위에서부터 차례로 이런 약속을 지켜요.
// 1) 로그인하지 않은 사람은 보호된 주소에서 401(로그인이 필요해요)을 받는다.
// 2) 로그인하지 않은 사람의 요청 때문에 서버에 세션(번호표 보관함)이 생기지 않는다.
// 3) 무언가를 바꾸는 요청(POST)에 우리 화면의 표시(헤더)가 없으면 403 으로 막힌다.
// 4) 가입할 때 잘못 적으면 400 과 한국어 안내 문장이 돌아간다.
// 5) 가입, 로그인, 내 정보, 로그아웃이 처음부터 끝까지 약속대로 이어진다.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
// - 테스트 하나만 돌리려면 그 메서드 이름 왼쪽의 초록색 세모를 눌러요.
// - MySQL 을 켜 두지 않아도 돼요. 테스트는 진짜 DB 대신 임시 DB(H2)를 쓰기 때문이에요.
//   (아래 클래스 위에 붙은 @AutoConfigureTestDatabase 가 그렇게 해 줘요.)
// - 시작할 때 스프링을 통째로 켜기 때문에 첫 결과가 나오기까지 조금 기다려야 해요.
// - 자바 코드를 고쳐서 깃허브에 올리면(PR 을 열거나 main 에 올리면) 깃허브가 모든 테스트를
//   대신 돌려 줘요. 하나라도 빨간색이면 사이트에 반영되지 않아요.
//   (.github/workflows/deploy.yml 의 "1. 테스트" 단계)
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
// 이 파일에서는 실행과 확인이 한 문장에 붙어 있어요. 이렇게 읽으면 돼요.
//   mvc.perform( 어떤 요청을 보낼지 )      실행: 가짜 손님이 주문서를 내요
//       .andExpect( 결과가 이래야 한다 )   확인: 받은 결과를 약속과 비교해요
//
// [사이트에서 언제 실행되나요]
// 실행되지 않아요. 대신 사이트에서 사람이 하는 아래 동작을 가짜 요청으로 흉내 내요.
// - 회원가입 화면의 "가입하기" 버튼: POST /api/auth/signup (frontend/src/SignupForm.tsx)
// - 로그인 화면의 "로그인" 버튼: POST /api/auth/login (frontend/src/LoginForm.tsx)
// - 사이트를 처음 열거나 새로고침했을 때: GET /api/auth/me (frontend/src/App.tsx)
// - 메뉴 화면의 "로그아웃" 버튼: POST /api/auth/logout (frontend/src/App.tsx 의 logout)
// /api/hello 는 지금 화면에서는 부르지 않는 인사말 주소예요(HelloController.java).
// 테스트에서는 "로그인해야 쓸 수 있는 평범한 주소"의 대표로 써요.
//
// [앞뒤로 이어지는 파일]
// 이 파일을 부르는 코드는 없어요. JUnit(테스트를 실행해 주는 도구)이 직접 실행해요.
// 이 파일이 보낸 가짜 요청은 진짜 요청과 같은 길을 지나가요.
//   이 파일
//   → 문지기 1: CsrfHeaderInterceptor (우리 화면이 보낸 요청인지 헤더로 확인)
//   → 문지기 2: LoginCheckInterceptor (로그인했는지 확인)
//   → 문지기 3: AccountMatchInterceptor (다른 탭에서 계정이 바뀌지 않았는지 확인.
//                이 파일의 요청에는 이 문지기가 보는 헤더가 없어서 그냥 통과해요)
//   → AuthController (가입, 로그인, 내 정보, 로그아웃 창구) 또는 HelloController
//   → SignupValidator (가입 주문서에 잘못 적힌 칸이 없는지 확인), AuthService (실제 처리)
//   → UserRepository → 임시 DB(H2)
// 문지기를 어느 주소 앞에 어떤 순서로 세울지는 WebConfig.java 가 정해요.
// 가짜 요청을 만드는 모양은 다른 테스트 파일도 같아요. 이 파일을 읽어 두면 나머지도 읽혀요.
//
// [이 파일에 나오는 낯선 말]
// - 테스트: 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 사람이 매번 눌러 보지
//   않아도 돼요.
// - JUnit: 테스트를 실행해 주는 도구예요. @Test: "이 메서드는 테스트"라는 이름표예요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - andExpect(...), assertThat(...): "결과가 이래야 한다"고 확인하는 줄이에요. 다르면
//   테스트가 실패(빨간색)해요.
// - 서버: 요청을 받아서 답을 돌려주는 프로그램이에요. 우리 서버는 이 자바 프로그램이에요.
// - 브라우저: 크롬처럼 사이트 화면을 보여 주는 프로그램이에요. 서버에 요청을 보내는 쪽이에요.
// - 요청(request): 브라우저가 서버에 보내는 "이거 해 주세요"예요.
// - 응답(response): 서버가 브라우저에 돌려주는 답이에요.
// - 주소(경로): /api/auth/login 처럼 "어디로 보내는 요청인지" 적은 글자예요.
// - GET / POST: 요청의 종류예요. GET 은 "보여 주세요", POST 는 "새로 만들거나 처리해
//   주세요"예요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 잘 됐는지 안 됐는지를 번호로 알려 줘요.
//   - 200 잘 됐어요 / 201 새로 만들었어요 / 204 잘 됐고 돌려줄 내용은 없어요
//   - 400 보낸 내용이 잘못됐어요 / 401 로그인이 필요해요 / 403 허용되지 않는 요청이에요
//   - 409 이미 있는 것과 부딪혀요
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을
//   짝지어 적어요.
// - 헤더(header): 요청에 내용과 따로 덧붙이는 "이름: 값" 한 줄이에요. 주문서 귀퉁이에 적는
//   메모 같은 거예요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 인터셉터: 요청이 컨트롤러에 닿기 전에 먼저 살펴보는 문지기예요.
// - 스프링(스프링 부트): 자바로 서버를 만들 때 쓰는 프레임워크예요. 요청 받기, DB 연결 같은
//   공통 일을 대신 해 줘요.
// - 어노테이션: @ 로 시작하는 이름표예요. 클래스나 메서드에 붙이면 스프링이 그것을 보고
//   알아서 처리해 줘요.
// - DB(데이터베이스): 데이터를 오래 보관하는 프로그램이에요. 서버를 껐다 켜도 내용이 남아요.
// - H2: 테스트할 때만 잠깐 쓰는 가벼운 DB 예요. 테스트가 끝나면 사라져요.
// - 해시(hash): 원래 값으로 되돌릴 수 없게 바꾼 값이에요. 비밀번호를 이렇게 바꿔서 저장해요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 속해요. 가입과 로그인처럼 "누구인지 확인하는 일"을
// 모아 둔 폴더예요. 진짜 코드는 src/main 아래에, 테스트는 src/test 아래에 같은 폴더 이름으로
// 나뉘어 있어요. 그래서 이 파일은 src/main 의 AuthController 와 폴더 이름이 같아요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// (문법) import static 은 "그 도구 안의 메서드를 이름만으로 바로 쓰겠다"는 뜻이에요.
// 그래서 아래에서 MockMvcRequestBuilders.get(...) 이라고 길게 쓰지 않고 get(...) 만 써요.
// - assertThat: "이 값이 이래야 한다"고 확인할 때 쓰는 메서드 (AssertJ 라는 확인 도구의 것)
// - get, post: 가짜 GET 요청, 가짜 POST 요청을 만드는 메서드
// - jsonPath: 응답으로 온 JSON 에서 값 하나를 집어서 확인하는 메서드
// - status: 응답의 상태 코드(200, 401 같은 번호)를 확인하는 메서드
// - StandardCharsets: 글자를 읽는 방식의 이름을 모아 둔 자바 기본 도구.
//   응답에 든 한글이 깨지지 않게 읽을 때 써요
// - Test: "이 메서드는 테스트"라는 이름표(@Test)
// - Autowired: "스프링이 만들어 둔 객체를 이 칸에 넣어 달라"는 이름표(@Autowired)
// - AutoConfigureTestDatabase, SpringBootTest, AutoConfigureMockMvc: 클래스 위에 붙이는
//   테스트용 이름표 세 개. 뜻은 클래스 바로 위에서 풀어요
// - MediaType: "보내는 내용이 어떤 양식인지"의 이름 목록. 여기서는 JSON 이라고 알릴 때 써요
// - MockHttpSession: 테스트에서 쓰는 가짜 세션(번호표 보관함)
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구
// - MvcResult: 가짜 요청 한 번의 결과 묶음. 보낸 요청과 받은 응답이 함께 들어 있어요
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

// ------------------------------------------------------------------------------------
// AuthApiTests: 가입, 로그인, 내 정보, 로그아웃 창구를 점검하는 테스트 묶음
// ------------------------------------------------------------------------------------
// 서버를 실제로 켜지 않고 가짜 요청을 보내서, 주소와 상태 코드와 문지기가 약속대로
// 움직이는지 확인해요.
// "서버를 실제로 켜지 않는다"는 것은 브라우저가 접속할 문을 열지 않는다는 뜻이에요.
// 컨트롤러, 문지기, 서비스 같은 서버 안의 객체는 진짜와 똑같이 만들어져서 일해요.
// 식당으로 치면 가게 문은 닫아 둔 채, 직원들은 모두 출근시켜 놓고 가짜 손님으로 연습하는
// 거예요.
//
// 클래스 위의 이름표(어노테이션) 세 개
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
//   스프링이 이 표시를 보면 컨트롤러, 서비스, 문지기 설정을 진짜 서버처럼 모두 만들어 둬요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
//   이 표시가 없으면 아래 mvc 칸에 넣어 줄 도구가 없어서 테스트가 시작하지 못해요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
//   그래서 MySQL 을 깔거나 켜지 않아도 테스트가 돌아요. 테스트에서 가입시킨 회원은
//   진짜 장부(MySQL)에 들어가지 않고, 테스트가 끝나면 임시 DB 와 함께 사라져요.
//
// (문법) class 는 설계도예요. 이 설계도 안의 @Test 메서드 하나하나가 테스트 한 개예요.
// 테스트 클래스는 앞에 public 을 붙이지 않아도 JUnit 이 찾아서 실행해 줘요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class AuthApiTests {

    // HEADER: 우리 화면이 요청에 붙여 보내는 표시(헤더)의 이름이에요. 값은 "X-Requested-With".
    // 헤더는 요청에 내용과 따로 덧붙이는 "이름: 값" 한 줄이에요.
    // 화면 코드(frontend/src/api.ts)는 모든 요청에 X-Requested-With: fetch 를 붙여요.
    // 문지기 1(CsrfHeaderInterceptor)은 POST 처럼 무언가를 바꾸는 요청에 이 헤더가 없으면
    // 403(허용되지 않는 요청이에요)으로 돌려보내요.
    // 같은 글자를 아래에서 여러 번 쓰기 때문에 이름을 붙여서 한 곳에 적어 두었어요.
    // 이렇게 하면 오타가 날 일이 줄고, 바꿀 때도 여기 한 곳만 고치면 돼요.
    // (문법) private 은 이 클래스 안에서만 쓸 수 있다는 표시, static 은 객체를 만들지 않고도
    // 쓸 수 있다는 표시, final 은 한 번 정하면 바꿀 수 없다는 표시예요.
    // String 은 글자를 담는 칸이에요. 바뀌지 않는 값의 이름은 이렇게 대문자로 적는 것이 관례예요.
    private static final String HEADER = "X-Requested-With";

    // mvc: 가짜 요청을 보내는 도구(MockMvc)를 담는 칸이에요. 식당 비유로는 가짜 손님이에요.
    // @Autowired 는 "스프링이 만들어 둔 객체를 이 칸에 넣어 달라"는 이름표예요.
    // 우리가 new 로 직접 만들지 않아요. 테스트가 시작될 때 스프링이 넣어 줘요.
    // 아래 모든 테스트가 mvc.perform(...) 으로 이 도구를 써요.
    @Autowired
    private MockMvc mvc;

    // ------------------------------------------------------------------------------
    // 테스트: 로그인하지 않은 사람은 보호된 주소에서 막힌다
    // ------------------------------------------------------------------------------
    // 메서드 이름 anonymousIsBlockedFromProtectedApi 는 "누구인지 모르는 손님(anonymous)은
    // 보호된 창구에서 막힌다"는 뜻이에요.
    // [지키는 약속]
    //   로그인하지 않고 /api 로 시작하는 주소를 부르면 401(로그인이 필요해요)이 돌아가요.
    //   가입(/api/auth/signup)과 로그인(/api/auth/login) 두 주소만 예외예요.
    // [왜 이 테스트가 있나요]
    //   막는 일은 문지기 2(LoginCheckInterceptor)가 해요. WebConfig 가 이 문지기를 /api 로
    //   시작하는 모든 주소 앞에 세우고, 가입과 로그인 두 주소만 빼 줘요.
    //   누가 WebConfig 를 고치다가 빼 주는 주소를 늘리거나 문지기를 세우는 줄을 지우면,
    //   로그인하지 않은 사람의 요청이 컨트롤러까지 들어가요.
    //   화면에서는 늘 로그인해서 쓰니까 눈으로는 알아채기 어려워요.
    //   그때 이 테스트가 빨간색으로 바뀌어서 알려 줘요.
    // [따라가 보기]
    //   1) 번호표(세션) 없이 GET /api/hello 를 보내요.
    //   2) 문지기 1 은 GET(보여 주세요) 요청이라서 그냥 통과시켜요.
    //   3) 문지기 2 가 세션에서 회원 번호를 찾아봐요. 없으니까 컨트롤러로 보내지 않고
    //      401 과 {"message":"로그인이 필요합니다."} 를 돌려줘요.
    //   4) /api/auth/me 와, 서버에 없는 주소 /api/no-such-api 도 401 이 되는지 확인해요.
    // (문법) void 는 "돌려주는 값이 없다"는 뜻이에요. 테스트는 확인만 하면 되기 때문이에요.
    // (문법) throws Exception 은 "이 안에서 예외(문제가 생겼다는 신호)가 나면 밖으로 그대로
    //   내보낸다"는 뜻이에요. mvc.perform 이 예외를 낼 수 있는 메서드라서 적어야 해요.
    //   예외가 밖으로 나가면 JUnit 이 그 테스트를 실패(빨간색)로 표시해요.
    @Test
    void anonymousIsBlockedFromProtectedApi() throws Exception {
        // 실행: 가짜 GET 요청을 /api/hello 로 보내요. 로그인 번호표(세션)는 주지 않았어요.
        // - get("/api/hello"): "종류는 GET, 주소는 /api/hello"인 주문서를 만들어요.
        // - mvc.perform(...): 그 주문서를 서버 안으로 들여보내요. 문지기부터 차례로 지나가요.
        mvc.perform(get("/api/hello"))
                // 확인 1: 상태 코드가 401(로그인이 필요해요)인지 봐요.
                // status() 는 응답의 상태 코드를, isUnauthorized() 는 "401 이어야 한다"를 뜻해요.
                // 401 이 아니면 여기서 테스트가 실패(빨간색)하고, 실제로 온 번호를 알려 줘요.
                // (문법) 줄 앞의 점(.)은 윗줄의 결과에 이어서 다음 일을 시킨다는 뜻이에요.
                // 한 문장이 길어서 줄을 나눠 쓴 것이고, 세미콜론(;)이 나올 때까지가 한 문장이에요.
                .andExpect(status().isUnauthorized())
                // 확인 2: 응답 내용(JSON)의 message 칸이 이 문장과 글자 하나까지 같은지 봐요.
                // jsonPath("$.message") 에서 $ 는 응답 JSON 전체, .message 는 그 안의 message 칸이에요.
                // 응답이 {"message":"로그인이 필요합니다."} 이므로 꺼낸 값은 "로그인이 필요합니다."예요.
                // 이 문장은 LoginCheckInterceptor 에 적혀 있어요. 거기서 문장을 바꾸면 여기도 바꿔야 해요.
                .andExpect(jsonPath("$.message").value("로그인이 필요합니다."));

        // 같은 확인을 /api/auth/me(지금 로그인한 사람이 누구인지 묻는 주소)로 한 번 더 해요.
        // 주소가 /api/auth 로 시작해도, 빼 준 두 주소(가입, 로그인)가 아니면 똑같이 막혀요.
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        // 서버에 없는 주소(/api/no-such-api)로도 보내 봐요. 이것도 401 이어야 해요.
        // 문지기 2 가 먼저 돌려보내기 때문에 404(그런 것이 없어요)가 나가지 않아요.
        // 로그인하지 않은 사람은 어떤 주소가 있고 없는지도 알아낼 수 없어요.
        mvc.perform(get("/api/no-such-api"))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 로그인하지 않은 사람의 요청으로는 세션이 생기지 않는다
    // ------------------------------------------------------------------------------
    // 메서드 이름 anonymousRequestDoesNotCreateSession 은 "누구인지 모르는 손님의 요청은
    // 세션을 만들지 않는다"는 뜻이에요.
    // [지키는 약속]
    //   로그인하지 않은 요청이 와도 서버는 세션(번호표 보관함)을 새로 만들지 않아요.
    //   세션은 로그인에 성공했을 때만 생겨요.
    // [왜 이 테스트가 있나요]
    //   서버가 세션을 달라고 하는 방법은 두 가지예요.
    //   - getSession(false): 있으면 주고, 없으면 만들지 말고 null(비어 있음)을 달라.
    //   - getSession() 또는 getSession(true): 없으면 새로 만들어서 달라.
    //   LoginSession 의 getUserId 는 일부러 첫 번째 방법을 써요. 누가 false 를 빼먹으면
    //   로그인도 하지 않은 요청이 올 때마다 보관함이 하나씩 새로 생겨요.
    //   식당으로 치면 입구에서 돌려보낸 손님에게도 번호표를 하나씩 뽑아 주는 셈이에요.
    //   쓸모없는 보관함이 서버 메모리에 쌓이는데, 화면에서는 아무 티도 나지 않아요.
    //   이 테스트가 그 실수를 잡아 줘요.
    // [따라가 보기]
    //   1) 번호표 없이 GET /api/hello 를 보내요. (문지기 2 가 401 로 돌려보내요.)
    //   2) 방금 보낸 요청에 세션이 딸려 있는지 물어봐요.
    //   3) null(없음)이면 통과예요.
    @Test
    void anonymousRequestDoesNotCreateSession() throws Exception {
        // 실행: 가짜 GET 요청을 보내고, 그 결과 묶음을 result 라는 이름으로 받아 둬요.
        // andReturn() 은 "확인은 내가 아래에서 직접 할 테니 결과를 통째로 달라"는 뜻이에요.
        // MvcResult 안에는 보낸 요청과 받은 응답이 함께 들어 있어요.
        MvcResult result = mvc.perform(get("/api/hello")).andReturn();

        // 확인: 그 요청에 세션이 없어야 해요.
        // - result.getRequest(): 방금 보낸 요청을 꺼내요.
        // - getSession(false): "세션이 있으면 주고, 없으면 만들지 말고 null 을 달라"예요.
        //   여기서 false 를 빼면 확인하려다가 세션을 만들어 버려서 확인이 되지 않아요.
        // - assertThat(값).isNull(): 값이 null(비어 있음)이어야 한다는 확인이에요.
        //   세션이 생겨 있으면 여기서 테스트가 실패(빨간색)해요.
        assertThat(result.getRequest().getSession(false)).isNull();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 바꾸는 요청(POST)에 우리 화면의 표시(헤더)가 없으면 막힌다
    // ------------------------------------------------------------------------------
    // 메서드 이름 writeRequestWithoutHeaderIsRejected 는 "헤더 없는 쓰기 요청은 거절된다"는
    // 뜻이에요.
    // [지키는 약속]
    //   POST 요청에 X-Requested-With 헤더가 없으면 403(허용되지 않는 요청이에요)과
    //   "잘못된 요청입니다."가 돌아가요. 로그인과 가입 주소도 예외가 아니에요.
    // [왜 이 테스트가 있나요]
    //   내가 우리 사이트에 로그인해 둔 채로 다른 사이트를 구경한다고 해 봐요. 그 사이트가
    //   나 몰래 우리 서버로 요청을 보낼 수 있어요. 이런 공격을 CSRF 라고 불러요.
    //   그래서 문지기 1(CsrfHeaderInterceptor)은 무언가를 바꾸는 요청에 우리 화면만 붙일 수
    //   있는 헤더를 요구해요. 다른 사이트의 페이지는 이 헤더를 붙여 보낼 수 없어요.
    //   (브라우저가 막아요. docs/explain/02-auth.md 의 "로그인하지 않은 사람 막기"에 있어요.)
    //   가입과 로그인은 문지기 2 에서는 빼 줬지만 문지기 1 에서는 빼 주지 않았어요.
    //   누가 헤더 검사를 지우거나 문지기 1 에도 예외 주소를 넣으면 이 테스트가 빨간색이 돼요.
    // [따라가 보기]
    //   1) 헤더 없이 POST /api/auth/login 을 보내요. 내용 자체는 멀쩡한 이메일과 비밀번호예요.
    //   2) 문지기 1 이 "POST 인데 X-Requested-With 가 없다"를 보고 바로 403 으로 돌려보내요.
    //      요청은 컨트롤러까지 가지 못해요. AuthController 는 403 을 돌려주는 일이 없어서,
    //      403 이 왔다는 것은 문지기 1 이 막았다는 뜻이에요.
    //   3) POST /api/auth/signup 도 같은 식으로 403 인지 확인해요.
    @Test
    void writeRequestWithoutHeaderIsRejected() throws Exception {
        // 실행: 가짜 POST 요청을 로그인 주소로 보내요. 일부러 헤더를 붙이지 않았어요.
        // post("/api/auth/login") 은 "종류는 POST, 주소는 /api/auth/login"인 주문서를 만들어요.
        mvc.perform(post("/api/auth/login")
                        // contentType(...): "실어 보내는 내용은 JSON 양식"이라고 알려요.
                        // 화면 코드(api.ts)도 요청마다 똑같이 알려요.
                        .contentType(MediaType.APPLICATION_JSON)
                        // content(...): 주문서에 실어 보내는 내용이에요. 풀어 쓰면 이런 JSON 이에요.
                        //   {"email":"a@example.com","password":"plan-test-77"}
                        // (문법) 자바에서 글자는 큰따옴표로 감싸요. 그런데 JSON 안에도
                        // 큰따옴표가 있어서, 그 앞마다 역슬래시(거꾸로 된 빗금)를 붙였어요.
                        // "이 큰따옴표는 글자의 끝이 아니라 글자의 일부"라는 표시예요.
                        .content("{\"email\":\"a@example.com\",\"password\":\"plan-test-77\"}"))
                // 확인 1: 상태 코드가 403(허용되지 않는 요청이에요)인지 봐요.
                .andExpect(status().isForbidden())
                // 확인 2: 안내 문장이 CsrfHeaderInterceptor 에 적힌 문장과 같은지 봐요.
                .andExpect(jsonPath("$.message").value("잘못된 요청입니다."));

        // 가입 주소로도 헤더 없이 보내 봐요. 내용은 가입 규칙에 맞는 값이에요.
        //   {"email":"a@example.com","password":"plan-test-77","nickname":"a"}
        // 그래도 403 이어야 해요. 막힌 까닭이 내용이 아니라 헤더라는 것을 보여 줘요.
        mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@example.com\",\"password\":\"plan-test-77\",\"nickname\":\"a\"}"))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 가입할 때 잘못 적으면 400 과 한국어 안내 문장이 돌아간다
    // ------------------------------------------------------------------------------
    // 메서드 이름 signupRejectsBadInputWithKoreanMessage 는 "가입은 잘못된 입력을 한국어
    // 문장과 함께 거절한다"는 뜻이에요.
    // [지키는 약속]
    //   가입 주문서가 규칙에 맞지 않으면 400(보낸 내용이 잘못됐어요)과, 무엇이 잘못됐는지
    //   알려 주는 한국어 문장이 돌아가요.
    // [왜 이 테스트가 있나요]
    //   가입 화면(SignupForm.tsx)은 "비밀번호 확인이 같은지"만 직접 보고, 나머지 규칙은
    //   서버가 돌려준 문장을 그대로 화면에 보여 줘요. 그래서 서버가 검사를 빠뜨리면 규칙에
    //   어긋난 회원이 그대로 가입되고, 문장이 틀리면 사용자가 무엇을 고쳐야 할지 몰라요.
    //   규칙과 문장은 SignupValidator 에 있어요. 거기서 규칙이나 문장을 바꾸면 이 테스트가
    //   빨간색이 돼요. 일부러 바꾼 것이라면 아래의 기대 문장도 같이 바꿔 주면 돼요.
    // [따라가 보기]
    //   1) 비밀번호를 7자("1234567")로 적어서 가입을 보내요. 헤더는 붙였어요.
    //   2) 문지기 1 은 헤더가 있어서 통과, 문지기 2 는 가입 주소라서 검사하지 않아요.
    //   3) AuthController 의 signup 이 SignupValidator.validate 로 주문서를 확인해요.
    //      비밀번호가 8자보다 짧아서 "비밀번호는 8자 이상이어야 합니다."가 나와요.
    //   4) 컨트롤러가 그 문장을 400 과 함께 돌려줘요. DB 에는 아무것도 저장되지 않아요.
    //   5) 이번에는 칸이 하나도 없는 빈 주문서 {} 를 보내요. "입력값을 확인해 주세요."가 와요.
    @Test
    void signupRejectsBadInputWithKoreanMessage() throws Exception {
        // 실행 1: 비밀번호가 7자인 가입 요청을 보내요.
        mvc.perform(post("/api/auth/signup")
                        // header(이름, 값): 요청에 헤더를 붙여요. 여기서는 X-Requested-With: fetch 예요.
                        // 우리 화면이 보낸 요청처럼 보이게 해서 문지기 1 을 통과하려는 거예요.
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        // 풀어 쓰면 {"email":"short@example.com","password":"1234567","nickname":"짧음"}
                        // 이메일과 닉네임은 멀쩡하고, 비밀번호만 7자라서 규칙(8자 이상)에 걸려요.
                        .content("{\"email\":\"short@example.com\",\"password\":\"1234567\",\"nickname\":\"짧음\"}"))
                // 확인: 상태 코드가 400(보낸 내용이 잘못됐어요)이고,
                .andExpect(status().isBadRequest())
                // 안내 문장이 SignupValidator 의 passwordError 에 적힌 문장과 같아야 해요.
                .andExpect(jsonPath("$.message").value("비밀번호는 8자 이상이어야 합니다."));

        // 실행 2: 아무 칸도 없는 빈 JSON {} 을 보내요. 이메일, 비밀번호, 닉네임이 모두 없어요.
        mvc.perform(post("/api/auth/signup")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                // 확인: 이것도 400 이에요. 서버가 고장 나서 500 이 나가면 안 돼요.
                .andExpect(status().isBadRequest())
                // 칸이 하나라도 비어 있으면 SignupValidator 는 더 보지 않고 이 문장을 돌려줘요.
                .andExpect(jsonPath("$.message").value("입력값을 확인해 주세요."));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 가입 → 로그인 → 내 정보 → 로그아웃이 처음부터 끝까지 이어진다
    // ------------------------------------------------------------------------------
    // 메서드 이름 signupLoginMeLogoutFlow 는 "가입, 로그인, 내 정보, 로그아웃의 흐름"이라는
    // 뜻이에요. 한 사람이 사이트에서 하는 일을 처음부터 끝까지 차례로 따라가요.
    // 이 파일에서 가장 긴 테스트예요. 아래 여덟 단계의 번호가 코드 안의 번호와 같아요.
    // [지키는 약속]
    //   1단계. 가입하면 201 이 오고, 응답에 비밀번호와 관련된 글자가 없고, 로그인은 안 된 상태다.
    //   2단계. 대소문자만 다른 같은 이메일로 또 가입하면 409 가 온다.
    //   3단계. 비밀번호가 틀린 것과 이메일이 없는 것은 똑같은 답(401, 같은 문장)을 받는다.
    //   4단계. 로그인 칸을 비우면 400 이 온다.
    //   5단계. 로그인하면 200 이 오고 새 세션이 생긴다. 미리 들고 있던 세션은 버려진다.
    //   6단계. 로그인한 세션으로는 내 정보와 보호된 주소를 쓸 수 있다.
    //   7단계. 헤더 없는 로그아웃은 403 이고, 로그인은 풀리지 않는다.
    //   8단계. 로그아웃하면 204 가 오고, 그 세션으로는 다시 401 이 된다.
    // [왜 이 테스트가 있나요]
    //   앞의 테스트들은 "막혀야 할 때 막히는지"를 봤어요. 이 테스트는 "되어야 할 때 되는지"와,
    //   그 사이사이에 숨어 있는 안전 장치를 봐요. 예를 들면 이런 실수를 잡아 줘요.
    //   - 응답에 회원 카드(User)를 통째로 실어 보내서 비밀번호 해시가 화면까지 나가는 실수
    //   - 이메일을 소문자로 맞추는 일을 빠뜨려서 같은 사람이 두 번 가입되는 실수
    //   - "없는 이메일입니다"라고 친절하게 알려 줘서, 누가 가입했는지 남이 알아낼 수 있게 되는 실수
    //   - 로그인할 때 예전 세션을 그대로 써서, 남이 미리 쥐여 준 번호표로 로그인되는 실수
    //   - 로그아웃했는데 서버의 세션이 남아서, 예전 번호표로 계속 들어올 수 있는 실수
    //   각 단계의 까닭은 아래 코드 바로 위에 적었어요.
    // [따라가 보기]
    //   이메일 "Flow@Example.com", 비밀번호 "plan-test-77", 닉네임 "흐름"으로 따라가요.
    //   1) 가입해요. 서버가 이메일을 "flow@example.com" 으로 바꿔 저장하고 201 을 줘요.
    //   2) "FLOW@example.com" 으로 또 가입해 봐요. 같은 이메일로 보고 409 를 줘요.
    //   3) 틀린 비밀번호로, 그리고 없는 이메일로 로그인해 봐요. 둘 다 401 과 같은 문장이에요.
    //   4) 빈 이메일과 빈 비밀번호로 로그인해 봐요. 400 이에요.
    //   5) 맞는 비밀번호로 로그인해요. 200 과 함께 새 세션(번호표)이 생겨요.
    //   6) 그 세션으로 /api/auth/me 와 /api/hello 를 불러요. 둘 다 200 이에요.
    //   7) 헤더 없이 로그아웃을 보내요. 403 이고, 내 정보는 여전히 200 이에요.
    //   8) 헤더를 붙여 로그아웃해요. 204 이고, 같은 세션으로 내 정보를 부르면 401 이에요.
    // 테스트 하나가 끝나도 임시 DB 의 내용은 지워지지 않고 다음 테스트로 이어져요.
    // 그래서 이 테스트의 이메일(flow@example.com)은 다른 테스트가 쓰지 않는 것으로 골랐어요.
    // 누가 먼저 같은 이메일로 가입해 두면 1단계가 201 이 아니라 409 가 되기 때문이에요.
    @Test
    void signupLoginMeLogoutFlow() throws Exception {
        // 1단계. 가입해요. 201(새로 만들었어요)이 와야 하고, 응답에 비밀번호와 관련된 글자가
        // 없어야 해요.
        // 결과 묶음을 signup 이라는 이름으로 받아 둬요. 아래에서 응답 글자를 더 살펴보려고요.
        // (문법) MvcResult signup = ... 은 "오른쪽의 결과를 signup 이라는 칸에 담는다"예요.
        MvcResult signup = mvc.perform(post("/api/auth/signup")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        // 풀어 쓰면 이런 JSON 이에요. 이메일에 일부러 대문자를 섞었어요.
                        //   {"email":"Flow@Example.com","password":"plan-test-77","nickname":"흐름"}
                        // 비밀번호 plan-test-77 은 가입 규칙(8자 이상, 너무 쉬운 것 금지)을 통과해요.
                        .content("{\"email\":\"Flow@Example.com\",\"password\":\"plan-test-77\",\"nickname\":\"흐름\"}"))
                // 상태 코드가 201(새로 만들었어요)인지 봐요. AuthController 의 signup 이 성공하면 줘요.
                .andExpect(status().isCreated())
                // 응답의 email 칸이 전부 소문자인지 봐요. 대문자를 섞어 보냈는데도 소문자여야 해요.
                // AuthService 의 normalizeEmail 이 앞뒤 빈칸을 떼고 소문자로 바꿔서 저장하기 때문이에요.
                // 이렇게 맞춰 두어야 "Flow@..." 로 가입한 사람이 "flow@..." 로도 로그인할 수 있어요.
                .andExpect(jsonPath("$.email").value("flow@example.com"))
                // 응답의 nickname 칸이 보낸 닉네임과 같은지 봐요.
                .andExpect(jsonPath("$.nickname").value("흐름"))
                // 여기까지 확인한 뒤, 결과 묶음을 통째로 돌려받아요.
                .andReturn();
        // 응답 내용을 글자 그대로 꺼내요. 이런 모양의 JSON 글자예요.
        //   {"id":(회원 번호),"email":"flow@example.com","nickname":"흐름", ...}
        // StandardCharsets.UTF_8 은 한글이 깨지지 않게 읽는 방식을 정해 주는 값이에요.
        String signupBody = signup.getResponse().getContentAsString(StandardCharsets.UTF_8);
        // 응답 글자 어디에도 비밀번호와 관련된 것이 없어야 해요. 세 가지 글자를 찾아봐요.
        // - "password": 비밀번호 칸의 이름
        // - "Hash": 회원 카드(User)의 passwordHash 칸 이름에 들어 있는 글자
        // - "$2": 비밀번호를 해시로 바꾼 값이 시작하는 글자. 우리 서버의 해시는 $2a$10$ 로 시작해요
        // 컨트롤러는 회원 카드(User)를 그대로 보내지 않고, 보여도 되는 칸만 골라 담은
        // UserResponse 로 옮겨서 보내요. 누가 User 를 그대로 보내게 고치면 여기서 걸려요.
        // doesNotContain(글자) 는 "이 글자가 들어 있지 않아야 한다"는 확인이에요.
        assertThat(signupBody).doesNotContain("password").doesNotContain("Hash").doesNotContain("$2");
        // 가입만으로는 로그인되지 않아요. 가입 요청에 세션이 생기지 않았는지 봐요.
        // 화면도 가입이 끝나면 "가입이 완료되었습니다. 로그인해 주세요."와 함께 로그인 화면을
        // 보여 줘요(App.tsx). 서버가 여기서 세션을 만들면 화면과 서버의 생각이 어긋나요.
        assertThat(signup.getRequest().getSession(false)).isNull();

        // 2단계. 같은 이메일(대소문자만 다름)로 다시 가입해 봐요. 409(이미 있는 것과 부딪혀요)가
        // 와야 해요.
        // 풀어 쓰면 {"email":"FLOW@example.com","password":"plan-test-88","nickname":"또"}
        // 비밀번호와 닉네임은 규칙에 맞아요. 걸리는 까닭은 이메일 하나뿐이에요.
        // AuthController 의 signup 이 AuthService 의 emailExists 로 먼저 찾아보는데, 이때도
        // 이메일을 소문자로 바꿔서 찾기 때문에 "FLOW@..." 와 "flow@..." 를 같은 사람으로 봐요.
        mvc.perform(post("/api/auth/signup")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"FLOW@example.com\",\"password\":\"plan-test-88\",\"nickname\":\"또\"}"))
                // isConflict() 는 "409 이어야 한다"예요.
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 가입된 이메일입니다."));

        // 3단계. 틀린 비밀번호와 없는 이메일은 같은 답을 받아야 해요.
        // 기대하는 문장을 wrong 이라는 칸에 담아 두고, 아래 두 확인에서 똑같이 써요.
        // 같은 칸을 두 번 쓰니까 "두 경우의 문장이 같다"는 것이 코드에서도 바로 보여요.
        // 왜 같아야 하나요: "없는 이메일입니다"와 "비밀번호가 틀렸습니다"를 다르게 답하면,
        // 아무 이메일이나 넣어 보면서 누가 이 사이트에 가입했는지 알아낼 수 있어요.
        // 참고: 같은 이메일로 15분 안에 5번 로그인을 시도하면 429(너무 자주 시도했어요)로
        // 막혀요(LoginAttemptLimiter). 이 테스트는 한 이메일에 두 번까지만 시도해서 걸리지 않아요.
        String wrong = "이메일 또는 비밀번호가 올바르지 않습니다.";
        // 3-1. 있는 이메일(방금 가입한 사람)에 틀린 비밀번호를 넣어요.
        // 풀어 쓰면 {"email":"flow@example.com","password":"wrong-password"}
        mvc.perform(post("/api/auth/login")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"flow@example.com\",\"password\":\"wrong-password\"}"))
                // 401 이고, 문장은 wrong 칸에 담아 둔 것과 같아야 해요.
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(wrong));
        // 3-2. 가입한 적 없는 이메일(nobody@example.com)에 비밀번호를 넣어요.
        // 풀어 쓰면 {"email":"nobody@example.com","password":"plan-test-77"}
        // AuthService 의 login 은 두 경우 모두 null(비어 있음)을 돌려주고, 컨트롤러는 null 이면
        // 까닭을 가리지 않고 같은 401 과 같은 문장으로 답해요.
        mvc.perform(post("/api/auth/login")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\",\"password\":\"plan-test-77\"}"))
                // 3-1 과 똑같이 401 과 같은 문장이어야 해요.
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(wrong));

        // 4단계. 빈 값으로 로그인해 봐요. 400(보낸 내용이 잘못됐어요)이 와야 해요.
        // 풀어 쓰면 {"email":"","password":""} 예요. 칸은 있는데 안에 든 글자가 없어요.
        // AuthController 의 login 은 맨 먼저 이메일과 비밀번호가 비어 있는지 봐요.
        // 비어 있으면 시도 횟수를 세지도, DB 를 찾아보지도 않고 400 으로 답해요.
        // "틀렸다"(401)와 "적지 않았다"(400)를 구분해서 알려 주는 거예요.
        mvc.perform(post("/api/auth/login")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\",\"password\":\"\"}"))
                // isBadRequest() 는 "400 이어야 한다"예요.
                .andExpect(status().isBadRequest());

        // 5단계. 맞는 비밀번호로 로그인해요. 200(잘 됐어요)이 오고 세션이 생겨야 해요.
        // 그리고 미리 들고 있던 세션은 버려지고 새 세션으로 바뀌어야 해요.
        // 준비: 로그인하기 전부터 들고 있는 세션을 하나 만들어요. 이름은 oldSession(옛 세션)이에요.
        // "나쁜 사람이 미리 쥐여 준 번호표를 든 채로 로그인하는 손님"을 흉내 내는 거예요.
        // (문법) new 는 설계도(클래스)로 실제 물건(객체)을 하나 만든다는 뜻이에요.
        MockHttpSession oldSession = new MockHttpSession();
        // 실행: 옛 세션을 든 채로 로그인 요청을 보내고, 결과 묶음을 login 이라는 이름으로 받아요.
        MvcResult login = mvc.perform(post("/api/auth/login")
                        // session(...): 이 요청이 들고 갈 세션을 직접 건네줘요.
                        // 진짜 브라우저는 쿠키에 적힌 번호표 번호로 세션을 찾지만,
                        // 테스트에서는 쿠키 대신 세션 객체를 이렇게 손에 쥐여 줘요.
                        .session(oldSession)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        // 풀어 쓰면 {"email":"flow@example.com","password":"plan-test-77"}
                        // 1단계에서 가입한 이메일과 비밀번호예요.
                        .content("{\"email\":\"flow@example.com\",\"password\":\"plan-test-77\"}"))
                // isOk() 는 "200 이어야 한다"예요.
                .andExpect(status().isOk())
                // 응답에 로그인한 사람의 닉네임이 들어 있는지 봐요.
                .andExpect(jsonPath("$.nickname").value("흐름"))
                .andReturn();
        // 로그인 응답에도 비밀번호와 관련된 글자가 없어야 해요. 1단계와 같은 방식으로 확인해요.
        String loginBody = login.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(loginBody).doesNotContain("password").doesNotContain("Hash").doesNotContain("$2");
        // 로그인 요청에 지금 딸려 있는 세션을 꺼내서 session 이라는 이름으로 받아요.
        // AuthController 의 startSession 이 옛 세션을 버리고 새로 만든 세션이에요.
        // (문법) 앞의 (MockHttpSession) 은 "이 값을 MockHttpSession 종류로 다루겠다"는 표시예요.
        // getSession 이 돌려주는 종류가 더 넓어서, 아래에서 isInvalid() 를 쓰려면 이렇게 적어야 해요.
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        // 확인 1: 세션이 있어야 해요. isNotNull() 은 "비어 있지 않아야 한다"예요.
        assertThat(session).isNotNull();
        // 확인 2: 옛 세션은 버려졌어야 해요. isInvalid() 는 "이 세션이 버려졌나요"를 묻고,
        // isTrue() 는 "그 답이 '예'여야 한다"예요.
        assertThat(oldSession.isInvalid()).isTrue();
        // 확인 3: 새 세션의 번호(getId)가 옛 세션의 번호와 달라야 해요.
        // 왜 이렇게까지 보나요: 나쁜 사람이 자기가 아는 번호표를 남의 브라우저에 미리 심어 둘 수
        // 있어요. 로그인한 뒤에도 그 번호표를 그대로 쓰면, 나쁜 사람도 같은 번호표로 그 사람인
        // 척 들어올 수 있어요. 그래서 로그인에 성공하면 옛 번호표를 버리고 새 번호표를 줘요.
        assertThat(session.getId()).isNotEqualTo(oldSession.getId());

        // 6단계. 로그인한 세션으로는 내 정보와 보호된 주소를 쓸 수 있어야 해요.
        // 첫 번째 테스트에서 401 로 막혔던 두 주소를, 이번에는 새 세션을 들고 불러요.
        // 문지기 2 가 세션에서 회원 번호를 찾아내서 통과시켜요.
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                // 내 정보의 이메일이 가입한 이메일인지 봐요. 다른 사람의 정보가 나오면 안 돼요.
                .andExpect(jsonPath("$.email").value("flow@example.com"));
        // /api/hello 도 이제는 200 이에요.
        mvc.perform(get("/api/hello").session(session))
                .andExpect(status().isOk());

        // 7단계. 헤더 없는 로그아웃은 403 이고, 로그인은 그대로 남아 있어야 해요.
        // 로그아웃도 POST 라서 문지기 1 이 헤더를 확인해요. 문지기 1 은 다른 사이트가 나 몰래
        // 보내는 요청을 막으려고 있는 것이고, 로그아웃도 예외 없이 그 검사를 받아요.
        mvc.perform(post("/api/auth/logout").session(session))
                .andExpect(status().isForbidden());
        // 막힌 요청이 세션을 건드리지 않았는지 봐요. 내 정보가 여전히 200 이면 로그인이 그대로예요.
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk());

        // 8단계. 헤더를 붙여서 제대로 로그아웃해요. 204(잘 됐고 돌려줄 내용은 없어요)가 와야 해요.
        // isNoContent() 는 "204 이어야 한다"예요.
        mvc.perform(post("/api/auth/logout").session(session).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        // 서버가 그 세션을 정말로 버렸는지 봐요. AuthController 의 endSession 이 버려요.
        // 화면만 로그인 화면으로 바꾸고 서버의 세션을 남겨 두면, 번호표를 가진 사람은 계속
        // 들어올 수 있어요. 그래서 서버 쪽에서 버려졌는지를 직접 확인해요.
        assertThat(session.isInvalid()).isTrue();
        // 마지막으로, 버려진 세션을 들고 내 정보를 불러 봐요. 다시 401 이어야 해요.
        // 첫 번째 테스트의 "로그인하지 않은 사람"과 같은 상태로 돌아간 거예요.
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isUnauthorized());
    }

}
