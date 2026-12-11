// ====================================================================================
// 이 파일 한눈에 보기: LoginSession.java
// ====================================================================================
// [한마디로]
// 로그인한 사람의 번호표(세션)에 무엇을 적어 두는지 정해 두고, "지금 요청을 보낸 사람이 몇 번
// 회원인가"를 그 번호표에서 꺼내 주는 도우미예요. 식당으로 치면, 입장할 때 받은 번호표 뒷면에
// 적는 칸의 이름을 모아 둔 곳이에요.
//
// [왜 필요한가요]
// 번호표에 적는 쪽(AuthController)과 읽는 쪽(문지기, 설정)이 칸 이름을 서로 다르게 쓰면 읽지를
// 못해요. 이름을 한 곳에 모아 두면 글자 하나 틀려서 로그인이 풀리는 실수를 막을 수 있어요.
//
// [사이트에서 언제 실행되나요]
// 로그인할 때 AuthController 가 값을 적고, 그 뒤 /api 요청마다 문지기(config 폴더의
// LoginCheckInterceptor)가 읽어서 회원인지, 30분이 지나지 않았는지 살펴요.
// 비밀번호를 바꿀 때는 SettingsController 가 이 이름표를 써요.
//
// [앞뒤로 이어지는 파일]
// AuthController, LoginCheckInterceptor, SettingsController → 이 파일. 이 파일은 다른 파일을 부르지 않아요.
//
// [이 파일에 나오는 낯선 말]
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - static: 객체를 만들지 않고도 쓸 수 있다는 표시예요. final: 한 번 정하면 바꿀 수 없다는 표시예요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인, 로그아웃에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// - HttpServletRequest: 브라우저가 보낸 요청 하나를 담고 있는 객체. 여기서 세션을 꺼내요.
// - HttpSession: 위에서 말한 세션(번호표 보관함)
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

// "지금 요청을 보낸 사람이 몇 번 회원인가"를 세션에서 꺼내는 곳이에요.
// 세션에 넣는 값은 셋이에요 (로그인할 때 AuthController 가 넣어요).
// - USER_ID: 회원 번호
// - SESSION_VERSION: 로그인할 때의 로그인 판 번호(users.session_version). 비밀번호를 바꾸면
//   DB 의 번호가 올라가서, 이 번호가 DB 와 다른 세션(다른 브라우저·기기에 남은 로그인)은
//   문지기 2가 끝내요.
// - LAST_ACTIVE: 사람이 마지막으로 무언가를 한 시각(밀리초). 종 버튼의 1분 조회처럼 사람이
//   누르지 않은 요청은 이 값을 바꾸지 않아요. 30분이 지나면 문지기 2가 세션을 끝내요.
//
// (문법) final class 는 "이 클래스를 물려받아 확장할 수 없다"는 뜻이에요.
// 이 클래스는 객체를 만들지 않고 아래 이름표와 static 메서드만 쓰는 도구 모음이에요.
public final class LoginSession {

    // 세션에 값을 넣고 꺼낼 때 쓰는 이름표들이에요. 오른쪽 글자가 세션 안에 실제로 적히는 이름이에요.
    // 이 중 USER_ID 는 회원 번호를 넣고 꺼낼 때 써요.
    public static final String USER_ID = "userId";
    public static final String SESSION_VERSION = "sessionVersion";
    public static final String LAST_ACTIVE = "lastActiveAt";
    // 이 세션이 비밀번호를 바꾸는 중일 때만 있는 값이에요.
    // 바꾸고 나면 될 로그인 판 번호가 들어가요 (SettingsController 참고).
    public static final String PENDING_VERSION = "pendingSessionVersion";

    // 생성자를 private 으로 막아서 "new LoginSession()" 으로 객체를 만들지 못하게 해요.
    private LoginSession() {
    }

    // ------------------------------------------------------------------------------
    // getUserId: 로그인한 회원 번호 꺼내기
    // ------------------------------------------------------------------------------
    // [하는 일] 요청에 딸린 세션에서 회원 번호를 꺼내요.
    // [언제 불리나요] 누가 로그인한 사람인지 알아야 할 때 AuthController(me) 같은 곳이 불러요.
    // [받는 것] request = 브라우저가 보낸 요청 하나
    // [돌려주는 것] 로그인한 사람이면 회원 번호를, 아니면 null 을 돌려줘요.
    public static Long getUserId(HttpServletRequest request) {
        // false 는 "세션이 없으면 새로 만들지 말고 null 을 달라"는 뜻이에요.
        // 로그인하지 않은 사람에게 번호표를 새로 내주면 안 되니까요.
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }

        // 세션에서 회원 번호 칸을 꺼내요. 세션은 꺼낼 때 종류를 몰라서 일단 Object 로 받아요.
        Object value = session.getAttribute(USER_ID);
        // (문법) instanceof Long 은 "꺼낸 값이 정수(Long)인가"를 물어요. 맞을 때만 Long 으로 바꿔 돌려줘요.
        if (value instanceof Long) {
            return (Long) value;
        }
        // 칸이 비었거나 엉뚱한 종류면 로그인하지 않은 것으로 봐요.
        return null;
    }

    // 세션에 적힌 로그인 판 번호를 돌려줘요 (없으면 0).
    // (문법) a ? b : c 는 "a 가 맞으면 b, 아니면 c"예요. 여기서는 Integer 가 맞으면
    // 그 번호(version)를 돌려주고, 아니면 0 을 돌려줘요.
    public static int getSessionVersion(HttpSession session) {
        return session.getAttribute(SESSION_VERSION) instanceof Integer version ? version : 0;
    }

}
