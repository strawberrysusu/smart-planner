// ====================================================================================
// 이 파일 한눈에 보기: KeepAliveTests.java
// ====================================================================================
// [한마디로]
// "아직 쓰고 있어요" 알림(GET /api/auth/alive)이 약속대로 움직이는지 확인하는 테스트 파일이에요.
// 식당으로 치면, 자리에 앉아 오래 글만 쓰는 손님이 가끔 "저 아직 있어요" 하고 손을 드는 거예요.
// 손을 들면 가게(서버)는 "이 손님은 아직 계시구나" 하고 자리를 치우지 않아요.
//
// [왜 필요한가요]
// 우리 서버는 사람이 30분 동안 아무것도 하지 않으면 자동으로 로그아웃시켜요.
// 그런데 면접 답처럼 긴 글은 쓰는 동안 서버에 요청(request)이 하나도 가지 않아요.
// 그래서 예전에는 글을 쓰는 도중에 30분 로그아웃이 와 버렸어요 (Codex 3차 1번).
// 이제 화면은 사람이 글을 쓰는 동안 몇 분에 한 번 GET /api/auth/alive 를 보내요.
// 이 요청은 "사람이 한 요청"이에요. 그래서 머리글 X-Planner-Background 를 붙이지 않아요.
// (X-Planner-Background 는 종 버튼의 1분 조회처럼 사람이 누르지 않은 요청에 화면이 붙이는 표시예요.)
// 이 주소도 다른 주소와 똑같이 문지기 셋(로그인·30분·계정 확인)을 지나요.
// 이 테스트 파일이 없으면, 누가 코드를 고치다가 아래 둘 중 하나를 깨뜨려도 모르고 지나가요.
// - 글을 쓰는 사람이 다시 도중에 로그아웃되는 것
// - 이 알림이 이미 끝난 로그인이나 다른 계정의 로그인을 되살려 주는 것
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 29분 동안 글만 쓴 사람이 "아직 쓰고 있어요"를 보내면 200 을 받고, 답에 1800(30분을 초로)이 들어 있다
// - 그 뒤에는 "마지막으로 한 시각"이 방금으로 바뀌어 있어서, 다음 요청도 통과한다
// - 화면이 적어 보낸 회원 번호가 지금 로그인한 회원과 다르면 409 로 막힌다 (문지기 3)
// - 이미 30분이 지난 로그인은 이 알림으로도 살리지 못하고 401 로 끝난다 (문지기 2)
// - 로그인하지 않은 사람이 보내면 401 이다
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [사이트에서 언제 실행되나요]
// 이 테스트 파일은 사이트에서 실행되지 않아요. 개발자가 초록색 세모를 눌렀을 때만 돌아요.
// 이 파일이 확인하는 서버 코드는 이럴 때 돌아요.
// 로그인한 사람이 입력 칸에 글자를 치면 화면(frontend/src/App.tsx)이 api.ts 의 noteTyping 을 불러요.
// noteTyping 은 사람이 한 요청이 한동안 없었을 때만 GET /api/auth/alive 를 한 번 보내요.
// 보내는 간격은 서버가 알려 준 시간(30분)의 3분의 1이고, 길어도 5분이에요.
//
// [앞뒤로 이어지는 파일]
// 이 테스트 → (가짜 요청) → WebConfig 가 세워 둔 문지기 셋
//   문지기 1: CsrfHeaderInterceptor (바꾸는 요청에 정해진 머리글이 있는지 봐요. GET 은 검사하지 않아요)
//   문지기 2: LoginCheckInterceptor (로그인했는지, 30분이 지나지 않았는지 봐요)
//   문지기 3: AccountMatchInterceptor (화면이 적어 보낸 회원 번호가 로그인한 회원과 같은지 봐요)
// → AuthController 의 alive 메서드 (30분을 초로 바꾼 1800 을 돌려줘요)
// 테스트 준비에는 TestAccounts(가입하고 로그인한 사람을 만들어 주는 도우미)와
// LoginSession(세션 보관함에 넣는 값들의 이름표 모음)을 써요.
//
// [이 파일에 나오는 낯선 말]
// - 테스트: 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 사람이 매번 눌러 보지 않아도 돼요.
// - 서버: 요청을 받아서 답을 돌려주는 프로그램이에요. 우리 서버는 이 자바 프로그램이에요.
// - 요청(request): 브라우저가 서버에 보내는 "이거 해 주세요"예요.
// - 응답(response): 서버가 브라우저에 돌려주는 답이에요.
// - GET: 요청의 종류예요. GET 은 "보여 주세요"예요.
// - 주소(경로): `/api/auth/login` 처럼 "어디로 보내는 요청인지" 적은 글자예요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 잘 됐는지 안 됐는지를 번호로 알려 줘요.
//   200 잘 됐어요 / 401 로그인이 필요해요 / 409 이미 있는 것과 부딪혀요
// - JSON: 데이터를 글자로 적는 양식이에요. `{"email":"a@example.com"}` 처럼 이름과 값을 짝지어 적어요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 인터셉터: 요청이 컨트롤러에 닿기 전에 먼저 살펴보는 문지기예요.
// - 머리글(header): 요청에 덧붙여 보내는 "이름: 값" 모양의 꼬리표예요. 본문과 따로 실려 가요.
// - 스프링(스프링 부트): 자바로 서버를 만들 때 쓰는 프레임워크예요. 요청 받기, DB 연결 같은 공통 일을
//   대신 해 줘요.
// - 어노테이션: `@` 로 시작하는 이름표예요. 클래스나 메서드에 붙이면 스프링이 그것을 보고 알아서
//   처리해 줘요.
// - 빈(bean): 스프링이 프로그램을 켤 때 미리 만들어서 보관해 두는 객체예요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - H2: 테스트할 때만 잠깐 쓰는 가벼운 DB 예요. 테스트가 끝나면 사라져요.
// - 밀리초: 1초를 1000으로 나눈 시간이에요. 컴퓨터는 시각을 이 단위의 큰 숫자로 적어 둬요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/config 폴더(패키지)에 속해요.
// 문지기를 세우는 WebConfig 같은 설정 파일이 있는 폴더이고, 여기는 그 설정을 점검하는 테스트 쪽 폴더예요.
package com.planner.config;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// (문법) import static 은 도구의 메서드를 이름만으로 바로 쓰겠다는 뜻이에요.
//        그래서 아래에서 get(...), status() 처럼 앞에 클래스 이름 없이 쓸 수 있어요.
// - assertThat: "결과가 이래야 한다"고 확인하는 줄을 만드는 도구
// - get: "보여 주세요"(GET) 종류의 가짜 요청을 만드는 도구
// - jsonPath: 응답으로 온 JSON 에서 원하는 칸 하나를 집어내는 도구
// - status: 응답의 상태 코드(200, 401 같은 번호)를 확인하는 도구
// - Clock: "지금 몇 시인지" 알려 주는 시계 도구
// - Duration: "29분", "31분" 같은 시간의 길이를 담는 자바 기본 도구
// - Test: "이 메서드는 테스트"라는 이름표(@Test)
// - Autowired: 스프링이 보관해 둔 객체(빈)를 이 칸에 넣어 달라는 이름표
// - AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표
// - SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표
// - AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표
// - MockHttpSession: 테스트용 가짜 세션(번호표를 든 손님의 보관함)
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구
// - JsonPath: JSON 글자에서 원하는 칸의 값을 꺼내는 도구 (위의 jsonPath 는 확인용, 이것은 꺼내기용)
// - LoginSession: 세션 보관함에 넣는 값들의 이름표를 모아 둔 우리 클래스
// - TestAccounts: 테스트에서 "가입하고 로그인한 사람"을 빠르게 만들어 주는 우리 도우미 클래스
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.auth.LoginSession;
import com.planner.support.TestAccounts;

// 여기부터가 테스트 클래스예요. 왜 이 테스트가 생겼는지(Codex 3차 1번)는 맨 위 [왜 필요한가요]에 적어 두었어요.
// 클래스 위의 이름표(어노테이션) 세 개는 이런 뜻이에요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
//   그래서 문지기 셋과 AuthController 가 진짜 서버와 똑같이 준비돼요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
//   테스트가 만든 가짜 회원이 진짜 장부에 남지 않아요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class KeepAliveTests {

    // 가짜 손님 역할을 하는 도구(MockMvc)를 담는 칸이에요. 이것으로 가짜 요청을 보내요.
    // @Autowired 는 "스프링이 보관해 둔 것을 이 칸에 넣어 주세요"라는 이름표예요.
    // 우리가 new 로 만들지 않아도 스프링이 채워 줘요.
    @Autowired
    private MockMvc mvc;

    // 시계를 담는 칸이에요. 서버의 문지기 2(LoginCheckInterceptor)도 스프링이 보관한 이 시계로
    // "지금"을 재요. 테스트와 서버가 같은 시계를 봐야 "29분 전", "31분 전"이 어긋나지 않아요.
    @Autowired
    private Clock clock;

    // ------------------------------------------------------------------------------
    // minutesAgo: "지금부터 몇 분 전"의 시각을 숫자로 만들기 (테스트용 도우미)
    // ------------------------------------------------------------------------------
    // [하는 일] 지금 시각에서 minutes 분을 뺀 시각을 밀리초 숫자로 돌려줘요.
    // [언제 불리나요] 아래 테스트에서 "이 사람은 29분 전에 마지막으로 무언가를 했다"고 꾸밀 때 불려요.
    //   진짜로 29분을 기다릴 수는 없으니, 세션에 적힌 시각을 과거로 돌려놓는 거예요.
    // [받는 것] minutes = 몇 분 전인지 (예: 29)
    // [돌려주는 것] 그 시각을 나타내는 밀리초 숫자
    // [예로 따라가 보기] minutes 가 29 라면
    //   1) clock.millis() 로 지금 시각을 밀리초 숫자로 받아요.
    //   2) 29분을 밀리초로 바꾸면 29 x 60 x 1000 = 1,740,000 이에요.
    //   3) 1)에서 2)를 빼면 "29분 전"의 시각이 돼요.
    private long minutesAgo(long minutes) {
        // (문법) long 은 아주 큰 정수를 담는 종류예요. 밀리초 시각은 숫자가 커서 long 을 써요.
        // Duration.ofMinutes(minutes) 는 "minutes 분"이라는 시간의 길이를 만들고, toMillis() 가 밀리초로 바꿔요.
        return clock.millis() - Duration.ofMinutes(minutes).toMillis();
    }

    // ------------------------------------------------------------------------------
    // userIdOf: 이 세션으로 로그인한 사람의 회원 번호 알아내기 (테스트용 도우미)
    // ------------------------------------------------------------------------------
    // [하는 일] "지금 누구인지" 묻는 주소 /api/auth/me 에 가짜 요청을 보내고, 답에서 회원 번호(id)를 꺼내요.
    // [언제 불리나요] 아래 테스트에서 머리글 X-Planner-User 에 적을 내 회원 번호가 필요할 때 불려요.
    //   진짜 화면도 "나는 몇 번 회원의 화면이다"라고 이 머리글에 번호를 적어 보내요.
    // [받는 것] session = 로그인된 가짜 세션
    // [돌려주는 것] 회원 번호를 글자로 바꾼 것 (예: "7")
    // [알아 둘 것] /api/auth/me 도 문지기 2를 지나는 "사람이 한 요청"이에요.
    //   그래서 이 메서드를 부르면 세션의 "마지막으로 한 시각"도 지금으로 바뀌어요.
    // (문법) throws Exception 은 "이 안에서 문제가 생기면 부른 쪽으로 넘기겠다"는 뜻이에요.
    //        테스트에서는 문제가 넘어오면 그 테스트가 실패로 표시돼요.
    private String userIdOf(MockHttpSession session) throws Exception {
        // mvc.perform(...) 은 가짜 요청을 보내는 줄이에요. get("/api/auth/me") 는 "이 주소를 보여 주세요"이고,
        // .session(session) 은 "이 번호표를 든 손님으로 보내 주세요"예요.
        // andReturn() 은 결과를 통째로 받고, getResponse().getContentAsString() 은 응답 내용을 글자로 꺼내요.
        // 그래서 body 에는 {"id":7, ...} 같은 JSON 글자가 들어가요.
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        // JsonPath.read(body, "$.id") 는 그 JSON 에서 id 칸의 값을 꺼내요. "$" 는 JSON 전체, ".id" 는 그 안의 id 칸이에요.
        // (문법) (Number) 는 "이 값을 숫자로 다루겠다"는 표시예요. longValue() 로 정수로 바꾸고,
        //        String.valueOf(...) 로 글자로 바꿔요. 머리글에는 글자만 적을 수 있어서예요.
        return String.valueOf(((Number) JsonPath.read(body, "$.id")).longValue());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 글을 쓰는 동안 보내는 "아직 쓰고 있어요"가 로그인을 살려 둔다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    //   - 로그인한 사람이 GET /api/auth/alive 를 보내면 200 을 받고, 답의 idleSeconds 칸은 1800 이에요.
    //     (1800 초 = 30분. 화면은 이 값을 보고 다음 알림을 언제 보낼지 정해요.)
    //   - 이 요청 뒤에는 세션의 "마지막으로 한 시각"이 방금으로 바뀌어 있어요.
    //   - 그래서 그 뒤의 요청도 로그아웃 없이 통과해요.
    // [왜 이 테스트가 있나요]
    //   이 테스트가 없으면 이런 실수를 놓쳐요.
    //   - 누가 alive 주소를 지우거나 이름을 바꿔서, 화면의 알림이 실패하는 것
    //   - 답에서 idleSeconds 칸이 빠지거나 값이 달라져서, 화면이 알림 간격을 못 정하는 것
    //   그러면 긴 면접 답을 쓰던 사람이 다시 도중에 로그아웃돼요.
    // [따라가 보기]
    //   1) 가입, 로그인, 설문까지 마친 가짜 회원을 만들어요.
    //   2) 이 사람이 29분 전에 마지막으로 무언가를 한 것처럼 세션의 시각을 돌려놓아요.
    //   3) "아직 쓰고 있어요"를 보내요. 200 과 1800 이 돌아오는지 봐요.
    //   4) 세션의 "마지막으로 한 시각"이 1분 전보다 나중(방금)인지 봐요.
    //   5) 이어서 면접 질문 목록을 요청해서 200 으로 통과하는지 봐요.
    @Test
    void typingKeepsTheSessionAlive() throws Exception {
        // 준비. TestAccounts 의 surveyed 메서드가 가입 → 로그인 → 설문 답하기를 한 번에 해 주고,
        // 로그인된 세션(번호표)을 돌려줘요. 뒤의 글자들은 이메일, 닉네임, 상황(취업 준비), 쓰는 방식(혼자)이에요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "alive-typing@example.com", "글쓰는중", "JOB_SEEKER", "SOLO");

        // 29분 동안 다른 요청 없이 글만 쓴 상황을 꾸며요.
        // session.setAttribute(이름표, 값) 은 세션 보관함에 값을 적어 넣는 줄이에요.
        // LoginSession.LAST_ACTIVE 는 "사람이 마지막으로 무언가를 한 시각" 칸의 이름표예요.
        // 30분이 되기 1분 전이라 아직 로그아웃되지는 않은 상태예요.
        session.setAttribute(LoginSession.LAST_ACTIVE, minutesAgo(29));
        // 실행과 확인. "아직 쓰고 있어요"(GET /api/auth/alive)를 보내요.
        // .header("X-Planner-User", ...) 는 진짜 화면처럼 "나는 몇 번 회원의 화면"이라는 머리글을 붙이는 거예요.
        // 문지기 2가 이 요청을 "사람이 한 요청"으로 보고 "마지막으로 한 시각"을 지금으로 바꿔요.
        // (머리글 X-Planner-Background 를 붙이지 않았기 때문이에요.)
        mvc.perform(get("/api/auth/alive").session(session).header("X-Planner-User", userIdOf(session)))
                // .andExpect(...) 는 "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패(빨간색)해요.
                // status().isOk() 는 상태 코드가 200(잘 됐어요)이어야 한다는 뜻이에요.
                .andExpect(status().isOk())
                // jsonPath("$.idleSeconds") 는 응답 JSON 의 idleSeconds 칸을 가리켜요. 그 값이 1800 이어야 해요.
                // AuthController 의 alive 메서드가 로그인 유지 시간 30분을 초로 바꿔서 넣어 주는 값이에요.
                .andExpect(jsonPath("$.idleSeconds").value(1800));
        // 세션의 "마지막으로 한 시각"을 다시 꺼내서, 1분 전보다 나중(더 큰 숫자)인지 확인해요.
        // 29분 전으로 돌려놓았던 값이 방금으로 바뀌었다는 뜻이에요.
        // (문법) (Long) 은 꺼낸 값을 큰 정수로 다루겠다는 표시예요.
        // 알아 둘 것: 위에서 머리글에 넣을 번호를 얻으려고 부른 userIdOf 도 사람이 한 요청이에요.
        // 그래서 그 요청도 이 값을 지금으로 바꿔요. 이 줄은 두 요청을 거친 뒤의 값을 보는 거예요.
        assertThat((Long) session.getAttribute(LoginSession.LAST_ACTIVE)).isGreaterThan(minutesAgo(1));

        // 그래서 그 뒤의 저장도 통과해요. 로그인이 살아 있으니 다음 요청이 막히지 않는다는 뜻이에요.
        // 이 테스트에서는 면접 질문 목록 보기(GET /api/interview)를 보내서 200 이 오는지로 확인해요.
        mvc.perform(get("/api/interview").session(session)).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------
    // 테스트: "아직 쓰고 있어요"는 이미 끝난 로그인도, 다른 계정의 로그인도 살리지 못한다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    //   - 화면이 적어 보낸 회원 번호가 지금 로그인한 회원과 다르면 409 로 막혀요 (문지기 3).
    //   - 이미 30분이 지났으면 401 과 SESSION_ENDED 표시가 돌아오고, 세션은 없어져요 (문지기 2).
    //   - 로그인하지 않은 사람이 보내면 401 이에요.
    // [왜 이 테스트가 있나요]
    //   alive 주소는 "로그인을 늘려 주는" 주소라서, 문지기를 건너뛰면 위험해요.
    //   이 테스트가 없으면 이런 실수를 놓쳐요.
    //   - 누가 WebConfig 에서 이 주소를 문지기 검사에서 빼 주는 것. 그러면 30분이 지나 끝났어야 할
    //     로그인이 이 알림 하나로 되살아나거나, 로그인하지 않은 사람에게도 답이 나가요.
    //   - 다른 탭에서 계정이 바뀌었는데, 예전 계정 화면이 보낸 알림이 새 계정의 로그인을 늘려 주는 것.
    // [따라가 보기]
    //   1) 가짜 회원을 만들고 그 사람의 회원 번호를 알아 둬요.
    //   2) 머리글에 엉뚱한 번호 999999 를 적어 보내요. 409 가 와야 해요.
    //   3) 세션의 시각을 31분 전으로 돌려놓고 보내요. 401 과 SESSION_ENDED 가 오고 세션이 없어져야 해요.
    //   4) 세션 없이(로그인하지 않고) 보내요. 401 이 와야 해요.
    @Test
    void itCannotWakeAnEndedSessionOrAnotherAccount() throws Exception {
        // 준비. 위 테스트와 같은 방식으로 가입, 로그인, 설문까지 마친 가짜 회원을 만들어요.
        // 이메일이 위 테스트와 달라요. 같은 이메일로는 두 번 가입할 수 없기 때문이에요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "alive-ended@example.com", "늦음", "JOB_SEEKER", "SOLO");
        // 내 회원 번호를 미리 알아 둬요. 세션의 시각을 과거로 돌리기 전에 물어봐야 해요.
        // userIdOf 도 사람이 한 요청이라, 나중에 부르면 돌려놓은 시각이 다시 지금으로 바뀌기 때문이에요.
        String me = userIdOf(session);

        // 다른 탭에서 계정이 바뀐 화면이 보낸 것이면 409 (문지기 3).
        // 머리글에 내 번호가 아닌 999999 를 적어서 "예전 계정의 화면이 보낸 요청"을 흉내 내요.
        // 문지기 3(AccountMatchInterceptor)이 세션의 회원 번호와 다르다고 보고 컨트롤러에 넘기지 않아요.
        mvc.perform(get("/api/auth/alive").session(session).header("X-Planner-User", "999999"))
                // isConflict() 는 상태 코드가 409(이미 있는 것과 부딪혀요)여야 한다는 뜻이에요.
                // 여기서는 "화면의 계정과 로그인한 계정이 서로 다르다"는 뜻으로 쓰여요.
                .andExpect(status().isConflict());

        // 이미 30분이 지났으면 살리지 못하고 끝나요 (문지기 2).
        // 세션의 "마지막으로 한 시각"을 31분 전으로 돌려놓아요. 30분을 1분 넘긴 상태예요.
        session.setAttribute(LoginSession.LAST_ACTIVE, minutesAgo(31));
        // 이번에는 내 번호(me)를 맞게 적어 보내요. 그래도 문지기 2가 문지기 3보다 먼저 30분을 검사해요.
        mvc.perform(get("/api/auth/alive").session(session).header("X-Planner-User", me))
                // isUnauthorized() 는 상태 코드가 401(로그인이 필요해요)이어야 한다는 뜻이에요.
                .andExpect(status().isUnauthorized())
                // 응답 JSON 의 code 칸이 "SESSION_ENDED"(세션이 끝났다는 표시)여야 해요.
                // 화면은 이 표시를 보고, 서버가 보낸 까닭 문장을 로그인 화면에 보여 줘요.
                .andExpect(jsonPath("$.code").value("SESSION_ENDED"));
        // session.isInvalid() 는 "이 세션이 없어졌는지"를 알려 줘요. isTrue() 는 그 답이 "그렇다"여야 한다는 확인이에요.
        // 문지기 2가 401 만 돌려주는 것이 아니라 번호표 자체를 없앴는지 보는 거예요.
        assertThat(session.isInvalid()).isTrue();

        // 로그인하지 않았으면 401 이에요.
        // 이번에는 .session(...) 을 붙이지 않았어요. 번호표 없이 온 손님이라 문지기 2가 돌려보내요.
        mvc.perform(get("/api/auth/alive")).andExpect(status().isUnauthorized());
    }

}
