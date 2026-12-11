// ====================================================================================
// 이 파일 한눈에 보기: AccountMatchInterceptor.java
// ====================================================================================
// [한마디로]
// 문지기 3이에요. 화면이 "나는 몇 번 회원의 화면이다"라고 적어 보낸 번호(X-Planner-User 머리글)가
// 지금 세션(번호표)의 회원 번호와 같은지 봐요. 다르면 아무것도 하지 않고 돌려보내요.
// 식당으로 치면, 주문서에 적힌 손님 이름과 번호표의 주인이 같은 사람인지 입구에서 맞춰 보는
// 직원이에요. 다르면 주문서를 주방(서비스)에 넘기지 않아요.
//
// [왜 필요한가요]
// 같은 브라우저의 탭들은 로그인 쿠키를 같이 써요. 탭 B 에서 로그아웃하고 다른 계정으로
// 로그인하면 쿠키는 새 계정 것으로 바뀌어요. 그런데 탭 A 의 화면은 예전 계정의 달력을
// 그대로 보여 주고 있어요. 이 파일이 없으면 탭 A 에서 누른 "일정 추가"가 새 계정에 저장돼요.
// 그래서 번호가 다르면 아무것도 하지 않고 409(이미 있는 것과 부딪혀요)로 돌려보내요.
// 화면은 이 409 를 받으면 "지금 누구인지"(/api/auth/me)를 다시 물어보고 화면을 새로 그려요.
//
// 머리글이 없는 요청(자동 테스트, curl 이라는 명령 도구로 보낸 요청)은 그대로 통과해요.
// 이것은 남을 막는 보안 장치가 아니에요. 우리 화면이 엇갈린 계정에 쓰지 않게 하는 장치예요.
// (남의 것을 막는 일은 문지기 2와 세션 회원 번호가 해요)
//
// [사이트에서 언제 실행되나요]
// 화면(frontend/src/api.ts)은 로그인한 뒤의 모든 요청에 X-Planner-User 머리글을 붙여요.
// 그래서 로그인한 사람이 달력, 팀, 목표 같은 화면에서 무엇을 누르든 이 코드가 먼저 돌아요.
// 다만 가입(/api/auth/signup), 로그인(/api/auth/login), "지금 누구인지"(/api/auth/me)
// 세 주소는 WebConfig 에서 빼 두어서 이 문지기를 거치지 않아요.
//
// [앞뒤로 이어지는 파일]
// WebConfig(문지기를 세우는 곳) → 문지기 1 CsrfHeaderInterceptor → 문지기 2 LoginCheckInterceptor
// → 이 파일(문지기 3) → 통과하면 각 컨트롤러.
// 이 파일은 LoginSession 의 getUserId 를 불러서 세션의 회원 번호를 꺼내요.
// 화면 쪽 짝은 frontend/src/api.ts(머리글을 붙이고 409 를 받는 곳)와 App.tsx(화면을 새로 그리는 곳)예요.
//
// [이 파일에 나오는 낯선 말]
// - 인터셉터: 요청이 컨트롤러에 닿기 전에 먼저 살펴보는 문지기예요.
// - 머리글(헤더, header): 요청 맨 앞에 "이름: 값" 꼴로 붙이는 덧붙임 표시예요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - 요청(request): 브라우저가 서버에 보내는 "이거 해 주세요"예요.
// - 응답(response): 서버가 브라우저에 돌려주는 답이에요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 잘 됐는지 안 됐는지를 번호로 알려 줘요.
// - JSON: 데이터를 글자로 적는 양식이에요. 이름과 값을 짝지어 적어요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 다른 곳에 있어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 config 폴더(패키지)에 있어요. 문지기와 공통 설정처럼,
// 여러 기능이 함께 쓰는 것을 모아 둔 폴더예요.
package com.planner.config;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - HandlerInterceptor: 스프링이 정해 둔 "문지기라면 이런 메서드가 있어야 한다"는 약속 목록
// - LoginSession: 세션에서 회원 번호를 꺼내는 일을 모아 둔 우리 클래스 (auth 폴더)
// - HttpServletRequest: 들어온 요청 하나를 담은 객체. 주소, 머리글, 세션을 여기서 꺼내요
// - HttpServletResponse: 돌려줄 응답 하나를 담은 객체. 상태 코드와 내용을 여기에 적어요
import org.springframework.web.servlet.HandlerInterceptor;

import com.planner.auth.LoginSession;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 문지기 3 클래스예요. (자세한 까닭은 맨 위 [왜 필요한가요]에 있어요)
// (문법) implements HandlerInterceptor 는 "이 클래스는 문지기 약속을 지킨다"는 뜻이에요.
//   이렇게 적어 두어야 스프링이 이 클래스를 문지기로 세울 수 있어요.
// 이 클래스에는 @ 이름표가 없어요. 스프링이 알아서 만들지 않고,
// WebConfig 의 addInterceptors 메서드가 new 로 직접 만들어서 세 번째 순서로 세워요.
public class AccountMatchInterceptor implements HandlerInterceptor {

    // 화면이 붙여 보내는 머리글의 이름이에요. 화면(frontend/src/api.ts)이 쓰는 이름과 같아야 해요.
    // 한쪽만 바꾸면 서버가 머리글을 찾지 못해서 이 검사가 조용히 꺼져요.
    // (문법) public static final 은 "어디서나 쓸 수 있고, 객체 없이 쓸 수 있고, 바꿀 수 없는 값"이에요.
    //   테스트(AccountMatchApiTests)도 이 이름을 가져다 써요.
    public static final String HEADER = "X-Planner-User";

    // ------------------------------------------------------------------------------
    // preHandle: 컨트롤러에 넘기기 전에 "화면의 회원"과 "세션의 회원"이 같은지 확인
    // ------------------------------------------------------------------------------
    // [하는 일] 머리글의 회원 번호와 세션의 회원 번호를 비교해요. 같으면 통과, 다르면 409 로 막아요.
    // [언제 불리나요] /api 로 시작하는 요청이 올 때마다 스프링이 불러요. 문지기 1, 2 를 통과한 뒤예요.
    //   (가입, 로그인, /api/auth/me 는 WebConfig 에서 빼 두어서 불리지 않아요)
    // [받는 것] request = 들어온 요청 / response = 돌려줄 응답 /
    //   handler = 이 요청을 맡을 컨트롤러 메서드 정보 (여기서는 쓰지 않아요)
    // [돌려주는 것] true 면 통과(다음 단계로 넘어가요) / false 면 여기서 끝(컨트롤러는 실행되지 않아요)
    // [예로 따라가 보기]
    //   탭 A 는 7번 회원의 달력을 띄워 둔 채이고, 탭 B 에서 9번 회원으로 다시 로그인했다면
    //   1) 탭 A 에서 "일정 추가"를 누르면 머리글에는 "7"이 적혀서 와요.
    //   2) 쿠키는 이미 9번 회원의 것이라서 세션의 회원 번호는 9 예요.
    //   3) "7"과 "9"가 달라서 일정은 저장되지 않고, 409 와 ACCOUNT_CHANGED 가 돌아가요.
    //   4) 화면은 이 답을 받고 "지금 누구인지" 다시 물은 뒤 9번 회원의 화면으로 새로 그려요.
    // (문법) @Override 는 "약속 목록(HandlerInterceptor)에 있는 메서드를 내가 채운다"는 표시예요.
    // (문법) throws Exception 은 "이 안에서 문제가 생기면 부른 쪽(스프링)에 넘긴다"는 뜻이에요.
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        // 1단계. 요청에서 X-Planner-User 머리글의 값을 꺼내요. 화면이 "나는 이 회원의 화면"이라고
        // 주장한(claimed) 번호예요. 글자로 와요. (예: "7") 머리글이 없으면 null 이 들어와요.
        String claimed = request.getHeader(HEADER);
        // 2단계. 머리글이 없으면 검사하지 않고 통과시켜요. 자동 테스트나 curl 로 보낸 요청이 여기에
        // 해당해요. 이 문지기는 보안 장치가 아니라 우리 화면의 엇갈림만 잡는 장치이기 때문이에요.
        // (문법) == null 은 "비어 있는가"를 묻는 거예요.
        if (claimed == null) {
            return true;
        }
        // 3단계. 세션에서 지금 로그인한 회원 번호를 꺼내요.
        // 문지기 2가 먼저 로그인을 확인했으므로 여기서는 회원 번호가 있어요.
        Long userId = LoginSession.getUserId(request);
        // 4단계. 두 번호가 같으면 통과시켜요.
        // String.valueOf(userId) 는 숫자 7 을 글자 "7"로 바꿔요. 머리글이 글자라서 글자끼리 비교해요.
        // (문법) && 는 "그리고"예요. 양쪽이 모두 맞아야 전체가 맞아요.
        //   userId != null 을 먼저 써서, 혹시 번호가 비어 있어도 같다고 잘못 판단하지 않게 해요.
        // (문법) 글자가 같은지는 == 가 아니라 equals 로 비교해요.
        if (userId != null && claimed.equals(String.valueOf(userId))) {
            return true;
        }

        // 5단계. 여기까지 왔다면 번호가 달라요. 요청을 처리하지 않고, 까닭을 적은 응답을 직접 만들어요.
        // SC_CONFLICT 는 409(이미 있는 것과 부딪혀요)에 붙여 둔 이름이에요.
        response.setStatus(HttpServletResponse.SC_CONFLICT);
        // 내용이 JSON 양식이고 한글이 깨지지 않는 글자 방식(UTF-8)이라고 브라우저에 알려요.
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        // 응답 내용을 적어요. message 는 사람에게 보여 줄 안내 문장이에요.
        // code 는 화면이 "계정이 바뀐 409"를 다른 409 와 가려내려고 보는 짧은 이름이에요.
        // frontend/src/api.ts 의 ACCOUNT_CHANGED 와 글자가 같아야 해요.
        // (문법) 따옴표 앞의 역슬래시 기호는 "이 따옴표는 글자의 끝이 아니라 글자 그 자체"라는 표시예요.
        response.getWriter().write(
                "{\"message\":\"다른 탭에서 계정이 바뀌었습니다. 화면을 다시 불러옵니다.\",\"code\":\"ACCOUNT_CHANGED\"}");
        // false 를 돌려주면 요청은 여기서 끝나요. 컨트롤러와 서비스는 실행되지 않아서 아무것도 저장되지 않아요.
        return false;
    }

}
