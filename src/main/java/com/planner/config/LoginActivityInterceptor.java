// ====================================================================================
// 이 파일 한눈에 보기: LoginActivityInterceptor.java
// ====================================================================================
// [한마디로]
// 문지기 4번이에요. 사람이 직접 누른 요청이 앞의 문지기들을 모두 통과했을 때 "이 사람이 방금까지
// 쓰고 있었어요"라고 기록하고, 로그인 유지 쪽지의 기한을 늘려 줘요. 식당으로 치면, 손님이 계속
// 앉아 계시는지 확인해서 입장 번호표의 유효 시간을 늘려 주는 직원 같은 거예요.
//
// [왜 필요한가요]
// 이 기록이 없으면 30분 쉬었는지를 알 수 없어요. 또 "이 기기에서 로그인 유지"를 켜 둔 사람의
// 쪽지(쿠키)가 쓰는 동안에도 줄어들기만 해서 어느 날 갑자기 로그인이 풀려요.
// 반대로 화면이 알아서 보내는 요청(종 버튼의 1분 조회 등)까지 시간을 늘려 주면, 창을 띄워 두기만
// 해도 영영 로그인이 풀리지 않아요. 그래서 사람이 직접 한 요청만 시간을 늘려 줘요.
//
// [사이트에서 언제 실행되나요]
// 로그인한 사람이 /api 로 요청을 보낼 때, 문지기 1, 2, 3 을 통과한 뒤에 돌아요. 가입, 로그인,
// Google 공개 주소, 로그아웃에는 서지 않아요(WebConfig 에서 정해요). 설정 화면에서 Google 계정을
// 연결할 때는 WebConfig 의 googleLinkGuard 가 이 문지기를 직접 불러요.
//
// [앞뒤로 이어지는 파일]
// LoginCheckInterceptor(문지기 2, 요청에 "주인 표"를 붙임) → 이 파일 → 컨트롤러
// 주인 표는 LoginSession 이 들고 있어요. 기기 쪽지의 기한 늘리기와 쿠키 쓰기는
// PersistentLoginService 가 맡아요.
//
// [이 파일에 나오는 낯선 말]
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - 이 기기에서 로그인 유지: 로그인 화면의 체크 칸이에요. 체크하면 브라우저를 닫아도
//   기기에 남은 쪽지(쿠키)로 다시 로그인된 상태가 돼요.
// - GET / PUT: 요청의 종류예요. GET 은 "보여 주세요", PUT 은 "고쳐 주세요"예요. HEAD 는
//   GET 과 같지만 본문 없이 머리글만 돌려 달라는 요청이에요.
// - 상태 코드 401: 로그인이 필요해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.config 폴더(패키지)에 있어요. 서버 전체에 걸린 설정과 문지기를 모아 둔 곳이에요.
package com.planner.config;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock: 지금 시각을 알려 주는 시계
// - HandlerInterceptor: "문지기가 되려면 갖춰야 할 약속"
// - LoginSession, Principal: 세션에 적는 이름들과 "이 요청의 주인" 표를 모아 둔 곳
// - PersistentLoginService: "이 기기에서 로그인 유지"를 맡는 곳
import java.time.Clock;

import org.springframework.web.servlet.HandlerInterceptor;

import com.planner.auth.LoginSession;
import com.planner.auth.LoginSession.Principal;
import com.planner.auth.PersistentLoginService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

// 인증을 마치고 계정도 맞는, 사람이 직접 한 요청만 "두 가지 기한"을 늘릴 수 있다는 뜻이에요.
// 두 가지 기한은 (1) 세션의 "마지막으로 쓴 시각" (30분 동안 쉬면 끝나는 기한)과
// (2) 기기 쪽지(로그인 유지)의 만료일이에요.
//
// final 은 "이 클래스를 이어받아 고칠 수 없다"는 뜻이고, 앞에 public 이 없어서
// 같은 폴더(config) 안에서만 쓸 수 있어요. WebConfig 가 이 문지기를 세워요.
final class LoginActivityInterceptor implements HandlerInterceptor {
    // "이 기기에서 로그인 유지" 쪽지를 맡는 곳이에요. 쪽지의 기한 늘리기와 쿠키 쓰기에 써요.
    private final PersistentLoginService devices;
    // 지금 시각을 알려 주는 시계예요. "마지막으로 쓴 시각"을 기록할 때 써요.
    private final Clock clock;

    // 생성자예요. WebConfig 가 이 문지기를 만들 때 넘겨 줘요.
    LoginActivityInterceptor(PersistentLoginService devices, Clock clock) {
        this.devices = devices;
        this.clock = clock;
    }

    // ------------------------------------------------------------------------------
    // preHandle: 사람이 쓰는 중이라고 기록하기
    // ------------------------------------------------------------------------------
    // [하는 일] 사람이 직접 한 요청이면 기한을 늘리고, 세션이 없으면 새로 만들어요.
    //   화면이 알아서 보낸 요청이면 읽기만 허용하고 기한은 늘리지 않아요.
    // [언제 불리나요] 문지기 1~3 을 통과한 /api 요청마다 스프링이 불러요.
    // [받는 것] request = 요청, response = 응답, handler = 이 요청을 맡을 메서드(쓰지 않아요)
    // [돌려주는 것] true 면 컨트롤러로 보내요. false 면 여기서 끝나고 401 이 브라우저로 가요.
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 1단계. 문지기 2가 요청에 붙여 둔 "이 요청의 주인" 표를 꺼내요.
        Principal principal = LoginSession.principal(request);
        // 2단계. 화면이 "사람이 누른 요청이 아니에요"라는 머리글(X-Planner-Background)을 붙였는지 봐요.
        // 종 버튼의 1분 조회처럼 화면이 알아서 보내는 요청이에요.
        if (request.getHeader(LoginCheckInterceptor.BACKGROUND_HEADER) != null) {
            // Polls can read with the request-scoped identity; never create a session or refresh either expiry.
            // Polls can read with the request-scoped identity; never create a session or refresh either expiry.
            // 이런 요청은 이번 요청 한 번만 쓰는 주인 표로 읽기만 할 수 있어요.
            // 세션을 새로 만들거나 두 기한을 늘리지는 않아요. 로그인 유지를 끄면 창만 켜 둔 채 30분이 지난 뒤
            // 다시 로그인해야 해요. 유효한 기기 쪽지가 남아 있으면 다음에 직접 보낸 요청에서 세션을 복원할 수 있어요.
            // 그래서 세션이 없는 상태(기기 쪽지로만 들어온 경우)에서 데이터를 바꾸는 요청(GET, HEAD 가
            // 아닌 것)이 오면 401 로 돌려보내요. (문법) ! 는 "아니다", && 는 "그리고", || 는 "또는"이에요.
            if (principal.session() == null && !("GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod()))) {
                return LoginCheckInterceptor.refuse(response, "로그인이 필요합니다.", true);
            }
            return true;
        }
        // 3단계. 사람이 직접 한 요청이에요. 기기 쪽지의 해시(장부에 적힌 모양)와, 브라우저가 들고 온
        // 쪽지 원본(token)을 꺼내요. 쪽지가 없으면 둘 다 null 이에요.
        String hash = principal.deviceHash();
        String token = PersistentLoginService.presented(request);
        // On success this endpoint clears the old device cookie; never send a competing renewal cookie.
        // On success this endpoint clears the old device cookie; never send a competing renewal cookie.
        // 비밀번호 바꾸기 요청(PUT /api/settings/password)은 성공하면 이 주소가 낡은 기기 쪽지를 직접 지워요.
        // 그 요청에서 기한 늘리기용 새 쪽지를 같이 보내면 서로 엇갈리니까, 이 요청만 따로 구분해 둬요.
        boolean passwordChange = "PUT".equals(request.getMethod())
                && (request.getContextPath() + "/api/settings/password").equals(request.getRequestURI());
        if (!passwordChange && !(request.getContextPath() + "/api/settings/auto-logout").equals(request.getRequestURI())
                && principal.renewalDue() && hash != null && token != null) {
            if (devices.renew(hash)) devices.writeCookie(request, response, token);
            else if (devices.valid(hash) == null) return LoginCheckInterceptor.refuse(response, "로그인이 필요합니다.", true);
        }
        // 5단계. 세션의 "마지막으로 쓴 시각"을 지금으로 바꿔요. 세션이 없으면(기기 쪽지로 들어온 경우)
        // 회원 번호, 로그인 판 번호, 기기 해시와 함께 새 세션을 만들어요. 여기서 이 사람이 다시 로그인된 모양이 돼요.
        HttpSession session = principal.session();
        if (session == null) {
            LoginSession.start(request, principal.userId(), principal.version(), hash, clock.millis());
        } else {
            // 한 번에 한 요청만 세션을 만지게 하고, 세션이 그 사이에 끝나 있으면(IllegalStateException)
            // 401 로 돌려보내요.
            synchronized (session) {
                try { session.setAttribute(LoginSession.LAST_ACTIVE, clock.millis()); }
                catch (IllegalStateException expired) { return LoginCheckInterceptor.refuse(response, "로그인이 필요합니다.", true); }
            }
        }
        // 모두 끝났어요. 컨트롤러로 보내요.
        return true;
    }
}
