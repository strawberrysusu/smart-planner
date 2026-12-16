// ====================================================================================
// 이 파일 한눈에 보기: TestAccounts.java
// ====================================================================================
// [한마디로]
// 테스트에서 "가입하고 로그인한 사람"을 한 줄로 만들어 주는 도우미예요.
// 식당으로 치면, 점검할 때마다 가짜 손님이 회원증을 만들고 입장 번호표를 받는 일을
// 직접 하지 않아도 되게, 미리 해 두고 번호표만 건네주는 직원이에요.
//
// [왜 필요한가요]
// 일정, 목표 같은 기능은 로그인한 사람만 쓸 수 있어요. 그래서 테스트마다 가입과 로그인을
// 되풀이해야 해요. 이 도우미가 없으면 모든 테스트 파일에 같은 코드를 복사해 붙여야 하고,
// 가입 규칙이 바뀔 때 파일마다 고쳐야 해요.
//
// [사이트에서 언제 실행되나요]
// 사이트에서는 실행되지 않아요. 테스트(src/test 폴더)에서만 쓰여요. 서버가 실제로 하는
// 가입(/api/auth/signup), 로그인(/api/auth/login), 설문(/api/survey) 요청을 가짜로 보내요.
//
// [앞뒤로 이어지는 파일]
// 여러 테스트 파일(auth 의 LoginLimitApiTests, calendar 의 CalendarApiTests 등) → 이 파일
// → 서버의 AuthController(가입, 로그인), SurveyController(설문)
//
// [이 파일에 나오는 낯선 말]
// - 테스트: 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 사람이 매번 눌러 보지
//   않아도 돼요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을
//   짝지어 적어요.
// - static: 객체를 만들지 않고도 쓸 수 있다는 표시예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.support 폴더(패키지)에 있어요.
// 여러 테스트가 함께 가져다 쓰는 도우미들을 모아 둔 곳이에요.
package com.planner.support;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - post, status: 가짜 POST 요청을 만드는 도구와, 응답의 상태 코드를 확인하는 도구
// - MediaType: "보내는 내용은 JSON 이에요" 같은 종류 이름을 담아 둔 목록
// - MockHttpSession: 테스트용 가짜 세션(입장 번호표 보관함)
// - MvcResult: 가짜 요청을 보낸 뒤 돌아온 결과 묶음
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;

// 테스트에서 "가입하고 로그인한 사람" 을 빠르게 만드는 도우미
// final 은 "이 클래스를 물려받아 확장할 수 없다"는 표시예요. 도구 모음일 뿐이라서 막아 둬요.
public final class TestAccounts {

    // 요청에 붙이는 머리글(요청 앞에 덧붙이는 표시)의 이름이에요.
    // 서버의 CsrfHeaderInterceptor(문지기)는 바꾸는 요청에 이 표시가 없으면 403 으로 막아요.
    // 그래서 가짜 요청에도 진짜 화면처럼 이 표시를 붙여요.
    public static final String HEADER = "X-Requested-With";

    // 테스트 계정의 비밀번호. 너무 쉬운 비밀번호(password1, 12345678 등)는 가입에서 막히므로 규칙을 통과하는 값을 쓴다
    // 모든 테스트 계정이 같은 비밀번호를 쓰면, 로그인할 때 따로 적어 둘 필요가 없어요.
    public static final String PASSWORD = "plan-test-77";

    // 생성자를 private 으로 막아 둬요. 이 클래스는 아래 static 메서드만 쓰는 도구 모음이라
    // 객체를 만들 일이 없어요. 실수로 new TestAccounts() 를 쓰지 못하게 하는 장치예요.
    private TestAccounts() {
    }

    // ------------------------------------------------------------------------------
    // signUpAndLogin: 가입하고 로그인하기
    // ------------------------------------------------------------------------------
    // [하는 일] 이메일과 닉네임으로 새 회원을 만들고, 곧바로 로그인해서 번호표(세션)를 받아요.
    // [언제 불리나요] 로그인한 사람이 필요한 테스트가 준비 단계에서 불러요.
    // [받는 것] mvc = 가짜 요청 도구, email = 가입할 이메일, nickname = 가입할 닉네임
    // [돌려주는 것] 로그인된 세션. 이 세션을 다음 가짜 요청에 붙이면 "로그인한 손님"이 돼요.
    // [예로 따라가 보기]
    //   이메일 "a@example.com", 닉네임 "철수"로 부르면
    //   1) 가입 요청을 보내고 201(새로 만들었어요)이 오는지 확인해요.
    //   2) 같은 이메일과 PASSWORD 로 로그인 요청을 보내고 200(잘 됐어요)이 오는지 확인해요.
    //   3) 그 로그인 요청에 딸려 만들어진 세션을 꺼내서 돌려줘요.
    // 가입이나 로그인이 약속과 다르게 끝나면 여기서 테스트가 실패해요.
    // throws Exception 은 "중간에 문제가 생기면 예외(문제가 생겼다는 신호)를 밖으로 던진다"는 뜻이에요.
    private static void verify(MockMvc mvc, String email, String code) throws Exception {
        mvc.perform(post("/api/auth/signup/verify")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isCreated());
    }

    // 인증번호 요청을 보내고 로컬 발송함에서 방금 보낸 6자리 코드를 꺼내요.
    public static String requestSignUp(MockMvc mvc, String email, String password, String nickname) throws Exception {
        String normalized = email.trim().toLowerCase(java.util.Locale.ROOT);
        mvc.perform(post("/api/auth/signup")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"nickname\":\"" + nickname + "\"}"))
                .andExpect(status().isOk());
        for (int i = 0; i < 1000; i++) {
            String body = mvc.perform(get("/api/auth/mail-outbox"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            String code = null;
            List<java.util.Map<String, Object>> messages = JsonPath.read(body, "$.messages");
            for (java.util.Map<String, Object> message : messages) {
                if ("signup".equals(message.get("kind")) && normalized.equals(message.get("to"))) {
                    code = String.valueOf(message.get("code"));
                }
            }
            if (code != null) return code;
            Thread.sleep(10);
        }
        throw new AssertionError("가입 인증번호가 로컬 발송함에 나타나지 않았습니다: " + email);
    }

    // 가입 인증번호 확인까지 마쳐 실제 계정을 만들어요.
    public static void signUp(MockMvc mvc, String email, String nickname) throws Exception {
        String code = requestSignUp(mvc, email, PASSWORD, nickname);
        verify(mvc, email, code);
    }

    public static MockHttpSession signUpAndLogin(MockMvc mvc, String email, String nickname) throws Exception {
        // 1단계. 가입 인증번호를 보내고, 로컬 발송함에서 꺼낸 코드로 계정을 만들어요.
        signUp(mvc, email, nickname);

        // 2단계. 방금 만든 계정으로 로그인해요. 응답을 login 이라는 이름의 상자에 담아 둬요.
        MvcResult login = mvc.perform(post("/api/auth/login")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                // isOk() 는 200(잘 됐어요)이에요. 로그인이 막히면 여기서 실패해요.
                .andExpect(status().isOk())
                // andReturn() 은 "확인이 끝난 결과를 손에 받아 둔다"는 뜻이에요.
                .andReturn();
        // 3단계. 로그인 요청에 딸려 만들어진 세션(번호표 보관함)을 꺼내서 돌려줘요.
        // getSession(false) 의 false 는 "없으면 새로 만들지 말고 있는 것만 달라"는 뜻이에요.
        // 앞 괄호의 (MockHttpSession) 은 "이것을 테스트용 세션으로 취급한다"는 표시예요.
        return (MockHttpSession) login.getRequest().getSession(false);
    }

    // ------------------------------------------------------------------------------
    // surveyed: 설문까지 마친 세션
    // ------------------------------------------------------------------------------
    // [하는 일] 가입과 로그인에 더해, 설문(지금 상황과 쓰는 방식 고르기)까지
    // 끝낸 상태의 세션을 만들어요.
    // [언제 불리나요] 설문을 끝낸 사람이어야 쓸 수 있는 기능을 확인하는 테스트가 준비 단계에서 불러요.
    // [받는 것] 이메일과 닉네임(위와 같아요), situation = 지금 상황, useType = 쓰는 방식
    // [돌려주는 것] 설문까지 마친 사람의 세션
    // 설문을 한 번 더 보내면 서버가 409(이미 있는 것과 부딪혀요)로 막아요. SurveyController 의
    // submit 메서드를 열어 확인했어요.
    public static MockHttpSession surveyed(MockMvc mvc, String email, String nickname, String situation,
            String useType) throws Exception {
        // 1단계. 위의 signUpAndLogin 으로 가입하고 로그인해서 세션을 받아요.
        MockHttpSession session = signUpAndLogin(mvc, email, nickname);
        // 2단계. 그 세션을 붙여서 설문 요청을 보내요. .session(session) 이 "이 번호표를 든 사람이 보낸다"는 뜻이에요.
        // 번호표가 없으면 서버가 로그인하지 않은 사람으로 보고 401 로 막아요.
        mvc.perform(post("/api/survey")
                        .session(session)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        // 요청에 실을 JSON 이에요. 상황(situation)과 쓰는 방식(useType)을 담아요.
                        .content("{\"situation\":\"" + situation + "\",\"useType\":\"" + useType + "\"}"))
                // 설문이 잘 받아졌으면 200 이에요.
                .andExpect(status().isOk());
        // 3단계. 설문까지 끝난 세션을 돌려줘요.
        return session;
    }

}
