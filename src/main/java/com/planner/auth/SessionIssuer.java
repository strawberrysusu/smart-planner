// ====================================================================================
// 이 파일 한눈에 보기: SessionIssuer.java
// ====================================================================================
// [한마디로]
// 로그인에 성공한 사람에게 입장 번호표(세션)를 내주고, 필요하면 "이 기기에서 로그인 유지"
// 쪽지(쿠키)까지 챙겨 주는 창구예요. 식당으로 치면 입구에서 번호표를 발급하는 직원이에요.
//
// [왜 필요한가요]
// 이메일 로그인과 구글 로그인은 확인하는 방법만 다르고, 성공한 뒤에 하는 일은 같아야 해요.
// 이 일을 한 곳에 모아 두었어요. 두 로그인이 똑같은 순서로 옛 번호표와 옛 쪽지를 거두고
// 새것을 내주니, 한쪽만 빼먹는 실수가 생기지 않아요.
//
// [사이트에서 언제 실행되나요]
// 로그인 화면에서 이메일 로그인이나 구글 로그인이 성공한 바로 그 순간이에요.
//
// [앞뒤로 이어지는 파일]
// AuthController 의 login, GoogleAuthController 의 login → 이 파일의 start
// → PersistentLoginService(replace, writeCookie 등), LoginSession(start)
//
// [이 파일에 나오는 낯선 말]
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요.
// - 로그인 유지(rememberMe): 브라우저를 껐다 켜도 다시 로그인하지 않게 이 기기에 쪽지를 남기는 기능이에요.
// - 해시(hash): 원래 값으로 되돌릴 수 없게 바꾼 값이에요.
// - synchronized: 한 번에 한 요청만 들어오게 문을 잠그는 거예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/auth 폴더에 속해요. 가입, 로그인처럼 "누구인지 확인하는 일"을 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// - Clock: 지금 시각을 알려 주는 시계 (테스트에서는 가짜 시계를 끼울 수 있어요)
// - User: 회원 한 명을 나타내는 카드
// - HttpServletRequest, HttpServletResponse: 브라우저가 보낸 요청, 서버가 돌려줄 응답
// - HttpSession: 번호표(세션) 하나
import java.time.Clock;
import com.planner.user.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

// 비밀번호 로그인과 구글 로그인이 똑같은 방식으로 번호표와 기기 쪽지를 새로 내주고 거두게 해요.
//
// (문법) final class 는 "이 클래스를 물려받아 고쳐 쓸 수 없다"는 뜻이에요.
// 아래 생성자를 private 으로 막아서 이 클래스로 객체를 만들 수도 없어요.
// 쓰는 곳은 SessionIssuer.start(...) 처럼 이름으로 바로 불러요.
final class SessionIssuer {
    // private 이라서 밖에서 new SessionIssuer() 를 할 수 없어요. 객체 없이 start 만 쓰는 도구 모음이에요.
    private SessionIssuer() {}

    // ------------------------------------------------------------------------------
    // start: 로그인 성공 뒤 번호표 내주기
    // ------------------------------------------------------------------------------
    // [하는 일] 옛 번호표와 옛 기기 쪽지를 거두고, 새 번호표를 내주고, 로그인 유지를 켰으면 새 쪽지도 심어요.
    // [언제 불리나요] 이메일 로그인과 구글 로그인이 성공했을 때 각 컨트롤러가 불러요.
    // [받는 것] user = 로그인한 회원, rememberMe = "이 기기에서 로그인 유지" 체크 여부,
    //   httpRequest, response = 요청과 응답, devices = 기기 쪽지를 다루는 곳, clock = 시계
    // [돌려주는 것] 없어요. 번호표와 쪽지가 세션과 응답에 직접 실려요.
    // [예로 따라가 보기]
    //   로그인 유지에 체크하고 구글 로그인에 성공했고, 이전 번호표와 쪽지가 없다면
    //   1) 옛것이 없어서 거둘 것이 없어요.  2) devices.replace 가 새 쪽지 값을 만들어 장부에 적어요.
    //   3) LoginSession.start 가 새 번호표를 내줘요.  4) 새 쪽지가 있으니 writeCookie 로 브라우저에 심어요.
    static void start(User user, boolean rememberMe, HttpServletRequest httpRequest, HttpServletResponse response,
            PersistentLoginService devices, Clock clock) {
        // 1단계. 지금 이 브라우저가 들고 있는 번호표를 찾아요. false 는 "없으면 새로 만들지 말고 null 을 달라"예요.
        HttpSession previous = httpRequest.getSession(false);
        // 옛 번호표에 묶여 있던 기기 쪽지의 해시를 담을 칸이에요. 없으면 null 이에요.
        String previousHash = null;
        if (previous != null) {
            // 번호표를 다른 요청이 동시에 건드리지 못하게 잠그고 읽어요.
            synchronized (previous) {
                // 번호표 안에 적어 둔 기기 쪽지의 해시를 꺼내요.
                // 그 사이 번호표가 만료돼서 IllegalStateException 이 나면 그냥 넘어가요.
                // 브라우저가 내민 쪽지는 아래 replace 에서 어차피 함께 거둬요.
                try { previousHash = (String) previous.getAttribute(LoginSession.DEVICE_HASH); }
                catch (IllegalStateException expired) { /* the presented cookie is still revoked below */ }
            }
        }
        // 2단계. 이번 요청에 실려 온 기기 쪽지를 꺼내요. 없으면 null 이에요.
        String presented = PersistentLoginService.presented(httpRequest);
        // 옛 쪽지(번호표에 묶인 것, 브라우저가 내민 것)를 장부에서 지우고, rememberMe 가 true 면
        // 새 쪽지 값을 받아요. false 면 token 은 null 이에요. 쪽지는 값이 아니라 해시로 넘기는데,
        // 장부에도 해시만 적어 두기 때문이에요.
        String token = devices.replace(user, rememberMe, previousHash,
                PersistentLoginService.hash(presented));
        // 3단계. 새 번호표를 내줘요. 옛 번호표는 LoginSession.start 안에서 거두고, 회원 번호,
        // 로그인 판 번호, 새 쪽지의 해시, 지금 시각(밀리초)을 적어 넣어요.
        LoginSession.start(httpRequest, user.getId(), user.getSessionVersion(), PersistentLoginService.hash(token), clock.millis());
        // 4단계. 브라우저의 쪽지를 바꿔요. 새 쪽지가 생겼으면 심고, 새 쪽지는 없는데 옛 쪽지가 있었다면
        // (token 이 null) 브라우저의 옛 쪽지를 지우라고 알려요. 옛것도 새것도 없으면 아무것도 안 해요.
        if (token != null || presented != null || previousHash != null) devices.writeCookie(httpRequest, response, token);
    }
}
