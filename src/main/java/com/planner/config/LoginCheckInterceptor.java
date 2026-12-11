// ====================================================================================
// 이 파일 한눈에 보기: LoginCheckInterceptor.java
// ====================================================================================
// [한마디로]
// 요청이 컨트롤러에 닿기 전에 "이 사람이 로그인한 사람인가"를 먼저 확인하는 문지기예요.
// 식당으로 치면, 가게 입구에서 번호표(세션)를 보고 회원인지 먼저 확인하는 직원이에요.
// 회원이 아니면 주문 받는 직원(컨트롤러)에게 보내지 않고 입구에서 돌려보내요.
// 우리 서버에는 문지기가 세 명 있는데, 이 파일은 그중 두 번째라서 "문지기 2"라고 불러요.
//
// [왜 필요한가요]
// 이 파일이 없으면 로그인하지 않은 사람도 일정을 보거나 지우는 주소를 쓸 수 있어요.
// 컨트롤러마다 "로그인했나요"를 따로 쓰면 한 군데만 빠뜨려도 구멍이 생겨요.
// 그래서 입구 한 곳에서 전부 막아 두고, 가입과 로그인 두 주소만 열어 둬요.
// 새 주소를 /api 아래에 만들면 검사 코드를 쓰지 않아도 저절로 로그인 검사를 받아요.
//
// 로그인한 번호표(세션)여도 아래 둘 중 하나면 그 세션을 끝내고 401 로 돌려보내요.
// (독립 리뷰 A4·C2·D5)
// 1) 사람이 마지막으로 무언가를 한 뒤 30분이 지났어요.
//    화면의 종 버튼은 1분마다 알림을 조회해요. 이 조회도 "요청"이에요.
//    그래서 예전에는 창을 띄워 두기만 하면 로그인이 영영 풀리지 않았어요.
//    이제 화면은 사람이 누르지 않은 요청에 X-Planner-Background 머리글을 붙여요.
//    그런 요청은 "마지막으로 한 시각"을 바꾸지 않아요.
// 2) 세션에 적힌 로그인 판 번호가 DB 의 번호와 달라요.
//    그 뒤에 다른 곳에서 비밀번호를 바꿨다는 뜻이에요. (또는 회원이 지워졌어요.)
//    로그인 판 번호는 "비밀번호를 몇 번째 바꾼 상태인가"를 적어 둔 숫자예요.
//    비밀번호를 바꾸면 DB 의 번호가 1 올라가요.
//
// [사이트에서 언제 실행되나요]
// 화면이 /api 로 시작하는 주소로 요청을 보낼 때마다 실행돼요.
// 가입(/api/auth/signup)과 로그인(/api/auth/login) 두 주소만 빠져요.
// - 화면이 처음 뜰 때: 화면이 "지금 로그인한 사람이 누구인가요"(/api/auth/me)를 물어요.
//   로그인하지 않았으면 여기서 401 이 돌아가고, 화면은 로그인 화면을 보여 줘요.
// - 로그인한 뒤 무언가를 누를 때마다: 여기서 먼저 확인한 다음 컨트롤러로 넘어가요.
// - 종 버튼이 1분마다 알림을 조회할 때: 이때도 실행되지만 "마지막으로 한 시각"은 안 바꿔요.
// - 여기서 세션을 끝내면: 화면이 서버가 보낸 까닭 문장을 로그인 화면에 보여 줘요.
//
// [앞뒤로 이어지는 파일]
// WebConfig(문지기를 어느 주소 앞에 세울지 정하고, 이 문지기를 new 로 만들어요)
//   → 이 파일
//   → LoginSession(세션에서 회원 번호와 로그인 판 번호를 꺼내 줘요)
//   → UserRepository(DB 에서 이 회원의 로그인 판 번호를 읽어 와요)
// 세션에 회원 번호를 처음 적어 넣는 곳은 AuthController 예요. (로그인할 때)
// 통과한 요청은 그다음 문지기 3(AccountMatchInterceptor)을 거쳐 컨트롤러로 가요.
// 화면 쪽 짝은 frontend/src/api.ts 와 App.tsx 예요.
//
// [이 파일에 나오는 낯선 말]
// - 인터셉터: 요청이 컨트롤러에 닿기 전에 먼저 살펴보는 문지기예요.
// - 요청(request): 브라우저가 서버에 보내는 "이거 해 주세요"예요.
// - 응답(response): 서버가 브라우저에 돌려주는 답이에요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 401 은 "로그인이 필요해요"예요.
// - JSON: 데이터를 글자로 적는 양식이에요. 이름과 값을 짝지어 적어요.
// - 머리글(헤더): 요청이나 응답에 덧붙이는 "이름: 값" 모양의 쪽지예요.
// - DB(데이터베이스): 데이터를 오래 보관하는 프로그램이에요. 서버를 껐다 켜도 내용이 남아요.
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요.
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - 예외(exception): "문제가 생겼다"는 신호예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 config 폴더(패키지)에 있어요.
// config 는 문지기 세우기, 비밀번호 도구 등록 같은 "설정"을 모아 둔 폴더예요.
package com.planner.config;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock: "지금 몇 시인가"를 알려 주는 시계예요. 자바 기본 도구예요.
// - Duration: "3분", "30분" 같은 시간의 길이를 담는 자바 기본 도구예요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
// - HandlerInterceptor: 스프링이 정해 둔 "문지기라면 이런 메서드가 있어야 한다"는 약속이에요.
// - LoginSession: 세션에서 회원 번호와 로그인 판 번호를 꺼내는 우리 클래스예요.
// - UserRepository: DB 의 회원 표에서 꺼내고 넣는 일을 맡는 우리 리포지토리예요.
// - HttpServletRequest: 브라우저가 보낸 요청 하나를 담은 객체예요. (손님이 낸 주문서)
// - HttpServletResponse: 브라우저에 돌려줄 응답을 적는 객체예요. (손님에게 내줄 결과)
// - HttpSession: 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

import org.springframework.web.servlet.HandlerInterceptor;

import com.planner.auth.LoginSession;
import com.planner.user.UserRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

// 문지기 2예요. 로그인한 사람인지 확인하고, 아니면 컨트롤러까지 보내지 않고 401 로 돌려보내요.
// 로그인한 세션이어도 "30분 동안 쓰지 않음" 또는 "로그인 판 번호가 DB 와 다름"이면
// 그 세션을 끝내고 401 로 돌려보내요. 자세한 까닭은 맨 위 [왜 필요한가요]에 있어요.
// (독립 리뷰 A4·C2·D5)
//
// (문법) implements HandlerInterceptor 는 "이 클래스는 문지기의 약속을 지킨다"는 뜻이에요.
// 약속을 지키면 스프링이 요청마다 이 클래스의 preHandle 메서드를 먼저 불러 줘요.
// 이 클래스에는 @Component 같은 이름표가 없어요. 스프링이 알아서 만들지 않고,
// WebConfig 가 new LoginCheckInterceptor(...) 로 직접 만들어서 문지기 자리에 세워요.
public class LoginCheckInterceptor implements HandlerInterceptor {

    // 화면이 "사람이 누르지 않은 요청"(종 버튼의 1분 조회 등)에 붙이는 머리글의 이름이에요.
    // 화면 쪽 frontend/src/api.ts 에 적힌 이름과 글자까지 같아야 해요.
    // 한쪽만 바꾸면 서버가 그 요청을 "사람이 누른 요청"으로 잘못 알아요.
    // (문법) public static final 은 "어디서나 쓸 수 있고, 객체 없이 쓸 수 있고,
    // 한 번 정하면 바꿀 수 없는 값"이라는 뜻이에요. 이런 값을 상수라고 불러요.
    public static final String BACKGROUND_HEADER = "X-Planner-Background";
    // 세션이 끝났을 때의 응답에 붙이는 이름이에요.
    // 화면은 이 이름을 보고, 서버가 보낸 까닭 문장을 로그인 화면에 그대로 보여 줘요.
    // 화면 쪽 api.ts 에도 같은 글자가 적혀 있어요.
    public static final String SESSION_ENDED = "SESSION_ENDED";

    // 창고 담당(리포지토리)이에요. DB 에서 회원의 로그인 판 번호를 읽어 올 때 써요.
    // (문법) private final 은 "이 클래스 안에서만 쓰고, 한 번 넣으면 바꾸지 않는다"는 뜻이에요.
    private final UserRepository userRepository;
    // 시계예요. "지금 몇 시인가"를 물을 때 써요.
    // 시계를 밖에서 받아 오면, 테스트할 때 시간을 마음대로 돌린 가짜 시계를 넣을 수 있어요.
    private final Clock clock;
    // 사람이 아무것도 하지 않아도 로그인이 유지되는 시간이에요. 지금 값은 30분이에요.
    // 설정 파일(application.properties)의 server.servlet.session.timeout 값을 그대로 받아요.
    private final Duration idleLimit;

    // 생성자예요. 이 문지기 객체를 만들 때 한 번 실행돼요.
    // 부르는 곳은 WebConfig 의 addInterceptors 메서드예요.
    // WebConfig 가 창고 담당, 시계, 유지 시간을 넘겨주면 위의 세 칸(필드)에 넣어 둬요.
    public LoginCheckInterceptor(UserRepository userRepository, Clock clock, Duration idleLimit) {
        // (문법) this.userRepository 는 "이 객체의 칸"이고, 오른쪽은 방금 받은 값이에요.
        // 이름이 같아서 this 를 붙여 구분해요.
        this.userRepository = userRepository;
        this.clock = clock;
        this.idleLimit = idleLimit;
    }

    // ------------------------------------------------------------------------------
    // preHandle: 컨트롤러보다 먼저 실행되는 검사
    // ------------------------------------------------------------------------------
    // [하는 일] 이 요청을 보낸 사람이 로그인했는지, 그 로그인이 아직 살아 있는지 확인해요.
    // [언제 불리나요] /api 로 시작하는 요청이 올 때마다 스프링이 컨트롤러보다 먼저 불러요.
    //   가입과 로그인 주소는 WebConfig 에서 빼 두어서 여기로 오지 않아요.
    // [받는 것]
    //   request = 브라우저가 보낸 요청 (손님이 낸 주문서)
    //   response = 브라우저에 돌려줄 응답을 적는 곳
    //   handler = 이 요청을 맡을 컨트롤러 쪽 정보. 이 메서드에서는 쓰지 않아요.
    // [돌려주는 것] true 면 통과예요. 요청이 다음 문지기와 컨트롤러로 넘어가요.
    //   false 면 여기서 끝이에요. 컨트롤러는 실행되지 않고, 여기서 적은 401 응답이 돌아가요.
    // [예로 따라가 보기]
    //   로그인해 둔 채 창만 띄워 놓고 40분 뒤에 "다음 달" 버튼을 눌렀다면
    //   1) 세션에 회원 번호가 있어서 첫 검사는 지나가요.
    //   2) 종 버튼의 조회는 "마지막으로 한 시각"을 안 바꾸니, 그 시각은 40분 전 그대로예요.
    //   3) 40분은 30분보다 길어서 세션을 지워요.
    //   4) 401 과 "30분 동안 쓰지 않아서 로그아웃되었습니다. 다시 로그인해 주세요."가 돌아가요.
    //   5) 화면은 이 문장을 로그인 화면에 보여 줘요.
    // (문법) @Override 는 "약속(HandlerInterceptor)에 있는 메서드를 여기서 채운다"는 표시예요.
    // (문법) throws Exception 은 "이 안에서 문제가 생기면 부른 쪽으로 신호를 넘긴다"는 뜻이에요.
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        // 1단계. 세션에서 회원 번호를 꺼내요. LoginSession 의 getUserId 가 해 줘요.
        // 로그인한 사람이면 회원 번호(예: 3)가, 아니면 null(비어 있음)이 와요.
        // (문법) Long 은 큰 정수를 담는 종류예요. null 도 담을 수 있어요.
        Long userId = LoginSession.getUserId(request);
        // 회원 번호가 없으면 로그인하지 않은 사람이에요.
        // 401 과 "로그인이 필요합니다." 문장을 적고 false 를 돌려줘서 여기서 끝내요.
        // 큰따옴표 안의 글자는 JSON 양식이에요. message 라는 이름에 문장을 짝지어 적었어요.
        // (문법) 글자 안에 큰따옴표를 넣으려면 그 앞에 기울어진 막대를 붙여요.
        if (userId == null) {
            return refuse(response, "{\"message\":\"로그인이 필요합니다.\"}");
        }
        // 이 요청의 세션(번호표에 딸린 보관함)을 꺼내요.
        // false 는 "세션이 없으면 새로 만들지 말라"는 뜻이에요.
        // 위에서 회원 번호를 꺼냈으니 세션은 반드시 있어요.
        HttpSession session = request.getSession(false);
        // 시계에 지금 시각을 물어요. 밀리초(1000분의 1초) 단위의 큰 숫자로 받아요.
        // (문법) long 은 큰 정수를 담는 종류예요.
        long now = clock.millis();

        // 2단계. 사람이 마지막으로 무언가를 한 뒤 30분이 지났으면 세션을 끝내요.
        // 먼저 세션에 적어 둔 "사람이 마지막으로 무언가를 한 시각"을 꺼내요.
        // (문법) Object 는 "무엇이든 담을 수 있는 종류"예요. 세션은 꺼낼 때 종류를 몰라요.
        Object lastActive = session.getAttribute(LoginSession.LAST_ACTIVE);
        // (문법) lastActive instanceof Long last 는 두 가지를 한 번에 해요.
        // "꺼낸 값이 정수(Long)인가"를 묻고, 맞으면 last 라는 이름으로 쓸 수 있게 해 줘요.
        // (문법) && 는 "그리고"예요. 왼쪽과 오른쪽이 둘 다 맞아야 전체가 맞아요.
        // now - last 는 "마지막으로 무언가를 한 뒤 흐른 시간"이에요.
        // idleLimit.toMillis() 는 유지 시간(30분)을 밀리초로 바꾼 값이에요.
        // 흐른 시간이 유지 시간보다 길면 안으로 들어가요.
        if (lastActive instanceof Long last && now - last > idleLimit.toMillis()) {
            // 안내 문장에 넣을 "몇 분"을 구해요. 30분이면 30 이에요.
            // Math.max(1, ...) 는 둘 중 큰 쪽을 골라요.
            // 테스트에서 유지 시간을 3초처럼 짧게 잡으면 0분이 되는데, 그때는 1분이라고 적어요.
            long minutes = Math.max(1, idleLimit.toMinutes());
            // 아래 end 메서드로 세션을 지우고 401 과 까닭 문장을 돌려보내요.
            // (문법) 숫자 + 글자는 이어 붙이기예요. 30 + "분 동안..." 은 "30분 동안..."이 돼요.
            return end(session, response, minutes + "분 동안 쓰지 않아서 로그아웃되었습니다. 다시 로그인해 주세요.");
        }

        // 3단계. 로그인 판 번호가 DB 와 다르면 세션을 끝내요.
        // 이 세션이 지금 비밀번호를 바꾸는 중이면 "곧 바뀔 번호"도 맞는 것으로 봐요.
        // 비밀번호 바꾸기가 DB 에 저장된 뒤, 세션에 새 번호를 적기 전까지 아주 짧은 틈이 있어요.
        // 그 틈에 같은 브라우저의 다른 탭에서 요청이 오면 번호가 잠깐 어긋나 보여요.
        // 그때 바꾼 본인까지 로그아웃되지 않게 하려는 거예요.
        //
        // 먼저 DB 에서 이 회원의 로그인 판 번호를 읽어요. UserRepository 가 해 줘요.
        // 회원이 있으면 번호가 든 상자가, 회원이 지워졌으면 빈 상자가 와요.
        // (문법) Optional<Integer> 는 "정수가 들어 있을 수도, 비어 있을 수도 있는 상자"예요.
        Optional<Integer> dbVersion = userRepository.findSessionVersion(userId);
        // 세션에서 "곧 바뀔 번호"를 꺼내요. 비밀번호를 바꾸는 중일 때만 들어 있어요.
        // 평소에는 null(비어 있음)이에요. 이 값을 적어 두는 곳은 SettingsController 예요.
        Object pending = session.getAttribute(LoginSession.PENDING_VERSION);
        // 상자가 비어 있으면 DB 에 이 회원이 없다는 뜻이에요. (회원이 지워진 경우)
        // 세션을 지우고 401 과 "로그인이 필요합니다."를 돌려보내요.
        if (dbVersion.isEmpty()) {
            return end(session, response, "로그인이 필요합니다.");
        }
        // 상자에서 DB 의 번호를 꺼내요. 위에서 비어 있지 않은 것을 확인했으니 안전해요.
        // (문법) int 는 정수를 담는 종류예요.
        int current = dbVersion.get();
        // 아래 두 가지가 모두 맞으면 "다른 곳에서 비밀번호가 바뀌었다"고 보고 세션을 끝내요.
        // - 왼쪽: DB 의 번호가 세션에 적힌 번호와 달라요.
        //   (문법) != 는 "같지 않다"예요.
        // - 오른쪽: "곧 바뀔 번호"가 DB 의 번호와 같은 경우도 아니에요.
        //   (문법) 맨 앞의 느낌표 기호는 "아니다"예요. 괄호 안이 맞으면 틀림으로 뒤집어요.
        //   pending instanceof Integer p 는 "꺼낸 값이 정수인가"를 묻고 p 라는 이름을 붙여요.
        // 예: 세션 번호 0, DB 번호 1, 곧 바뀔 번호 없음이면 다른 곳에서 바꾼 것이라 끝내요.
        // 예: 세션 번호 0, DB 번호 1, 곧 바뀔 번호 1 이면 내가 바꾸는 중이라 통과해요.
        if (current != LoginSession.getSessionVersion(session) && !(pending instanceof Integer p && p == current)) {
            return end(session, response, "다른 곳에서 비밀번호가 바뀌어서 로그아웃되었습니다. 새 비밀번호로 다시 로그인해 주세요.");
        }

        // 4단계. 사람이 누른 요청이면 "마지막으로 한 시각"을 지금으로 바꿔요.
        // 종 버튼의 1분 조회 같은 요청은 바꾸지 않아요. 그래야 30분이 제대로 세어져요.
        // request.getHeader(...) 는 요청에서 그 이름의 머리글을 꺼내요. 없으면 null 이에요.
        // 머리글이 없으면(== null) 사람이 누른 요청이에요.
        // (문법) || 는 "또는"이에요. 왼쪽이나 오른쪽 중 하나라도 맞으면 전체가 맞아요.
        // 오른쪽(lastActive == null)은 세션에 시각이 아직 한 번도 안 적힌 경우예요.
        // 그때는 어떤 요청이든 지금 시각을 처음으로 적어 둬요.
        if (request.getHeader(BACKGROUND_HEADER) == null || lastActive == null) {
            session.setAttribute(LoginSession.LAST_ACTIVE, now);
        }
        // 모든 검사를 지났어요. true 를 돌려줘서 요청을 다음으로 보내요.
        return true;
    }

    // ------------------------------------------------------------------------------
    // end: 세션을 끝내고 401 로 돌려보내기
    // ------------------------------------------------------------------------------
    // [하는 일] 세션을 지우고, 401 과 까닭 문장을 응답에 적어요.
    //   응답에 code 라는 이름으로 SESSION_ENDED 를 붙여요.
    //   화면은 이것을 보고 까닭 문장을 로그인 화면에 그대로 보여 줘요.
    // [언제 불리나요] 위 preHandle 에서 세션을 끝내야 할 때 불러요. (세 군데)
    // [받는 것] session = 끝낼 세션 / response = 응답을 적는 곳 / message = 까닭 문장
    // [돌려주는 것] 언제나 false 예요. preHandle 이 그대로 돌려줘서 요청이 여기서 끝나요.
    // (문법) private 은 이 클래스 안에서만 부를 수 있다는 뜻이에요.
    private boolean end(HttpSession session, HttpServletResponse response, String message) throws Exception {
        // 세션(보관함)을 없애요. 브라우저에 번호표가 남아 있어도 더는 쓸 수 없어요.
        session.invalidate();
        // 글자를 이어 붙여서 JSON 을 만들고, 아래 refuse 메서드에 넘겨요.
        // 만들어지는 모양은 message 에 까닭 문장, code 에 SESSION_ENDED 를 짝지은 한 줄이에요.
        return refuse(response, "{\"message\":\"" + message + "\",\"code\":\"" + SESSION_ENDED + "\"}");
    }

    // ------------------------------------------------------------------------------
    // refuse: 401 응답을 적기
    // ------------------------------------------------------------------------------
    // [하는 일] 응답에 401 과 JSON 글자를 적어요. 세션은 건드리지 않아요.
    // [언제 불리나요] 로그인하지 않은 요청일 때 preHandle 이 바로 불러요.
    //   세션을 끝낼 때는 위 end 메서드가 불러요.
    // [받는 것] response = 응답을 적는 곳 / json = 응답에 실을 JSON 글자
    // [돌려주는 것] 언제나 false 예요. "통과시키지 않는다"는 뜻이에요.
    private boolean refuse(HttpServletResponse response, String json) throws Exception {
        // 상태 코드를 401(로그인이 필요해요)로 정해요.
        // SC_UNAUTHORIZED 는 숫자 401 에 이름을 붙여 둔 상수예요.
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        // "이 응답의 내용은 JSON 양식이에요"라고 브라우저에 알려요.
        response.setContentType("application/json");
        // 글자를 UTF-8 방식으로 적는다고 알려요. 이렇게 해야 한글이 깨지지 않아요.
        response.setCharacterEncoding("UTF-8");
        // 응답에 JSON 글자를 실제로 적어요. getWriter() 는 응답에 글자를 쓰는 펜이에요.
        response.getWriter().write(json);
        // false 를 돌려줘요. 요청은 컨트롤러로 가지 않아요.
        return false;
    }

}
