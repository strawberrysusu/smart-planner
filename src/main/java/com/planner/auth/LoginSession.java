// ====================================================================================
// 이 파일 한눈에 보기: LoginSession.java
// ====================================================================================
// [한마디로]
// 로그인한 사람의 번호표(세션)에 무엇을 적어 두는지 정해 두고, 로그인을 시작하고 끝내고, "지금 요청을
// 보낸 사람이 몇 번 회원인가"를 알려 주는 도우미예요. 식당으로 치면, 입장할 때 받는 번호표 뒷면에
// 적는 칸의 이름을 모아 두고, 번호표를 내주고 거두는 일도 맡는 곳이에요.
//
// [왜 필요한가요]
// 번호표에 적는 쪽(로그인 코드)과 읽는 쪽(문지기)이 칸 이름을 서로 다르게 쓰면 읽지를 못해요.
// 이름과 다루는 방법을 한 곳에 모아 두면 글자 하나 틀려서 로그인이 풀리는 실수를 막을 수 있어요.
//
// [사이트에서 언제 실행되나요]
// 로그인할 때 SessionIssuer 가 start 를 불러 번호표를 새로 내줘요. 그 뒤 /api 요청마다 문지기
// (config 폴더의 LoginCheckInterceptor)가 번호표를 읽어서 "지금 누구인가"를 이 파일의 authenticate
// 로 요청에 붙여 두고, 컨트롤러는 getUserId 나 principal 로 꺼내 써요. 로그아웃, 비밀번호 변경,
// 일정 시간 안 쓰고 있다가 끝날 때는 end 가 번호표를 거둬요.
//
// [앞뒤로 이어지는 파일]
// SessionIssuer, LoginActivityInterceptor → start / LoginCheckInterceptor → authenticate, end
// AuthController, SettingsController, GoogleAuthController 등 → getUserId, principal, end
// 이 파일은 다른 파일을 부르지 않아요.
//
// [이 파일에 나오는 낯선 말]
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - static: 객체를 만들지 않고도 쓸 수 있다는 표시예요. final: 한 번 정하면 바꿀 수 없다는 표시예요.
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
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


// "지금 요청을 보낸 사람이 몇 번 회원인가"를 다루는 곳이에요.
// 세션에 넣는 값은 아래 다섯 가지예요 (로그인을 시작할 때 start 가 넣어요).
// - USER_ID: 회원 번호
// - SESSION_VERSION: 로그인할 때의 로그인 판 번호(users.session_version). 비밀번호를 바꾸면
//   DB 의 번호가 올라가서, 이 번호가 DB 와 다른 세션(다른 브라우저·기기에 남은 로그인)은
//   문지기가 끝내요.
// - LAST_ACTIVE: 사람이 마지막으로 무언가를 한 시각(밀리초). 종 버튼의 1분 조회처럼 사람이
//   누르지 않은 요청은 이 값을 바꾸지 않아요. 정해 둔 시간(기본 30분)이 지나면 문지기가 세션을 끝내요.
// - PENDING_VERSION: 비밀번호를 바꾸는 중일 때만 있는 값이에요.
// - DEVICE_HASH: "이 기기에서 로그인 유지"를 켰을 때, 이 번호표와 이어진 기기 열쇠의 해시예요.
//   (해시는 원래 값으로 되돌릴 수 없게 바꾼 값이에요. 열쇠 원본은 서버 어디에도 저장하지 않아요.)
//   로그인 유지를 켜지 않았으면 비어 있어요.
//
// (문법) final class 는 "이 클래스를 물려받아 확장할 수 없다"는 뜻이에요.
// 이 클래스는 객체를 만들지 않고 아래 이름표와 static 메서드만 쓰는 도구 모음이에요.
public final class LoginSession {
    // 세션에 값을 넣고 꺼낼 때 쓰는 이름표들이에요. 오른쪽 글자가 세션 안에 실제로 적히는 이름이에요.
    // USER_ID 는 회원 번호를 넣고 꺼낼 때 써요.
    public static final String USER_ID = "userId";
    public static final String SESSION_VERSION = "sessionVersion";
    public static final String LAST_ACTIVE = "lastActiveAt";
    // 이 세션이 비밀번호를 바꾸는 중일 때만 있는 값이에요.
    // 바꾸고 나면 될 로그인 판 번호가 들어가요 (SettingsController 참고).
    public static final String PENDING_VERSION = "pendingSessionVersion";
    // 로그인 유지(기기 열쇠)의 해시를 적는 칸 이름이에요. 위 DEVICE_HASH 설명을 보세요.
    public static final String DEVICE_HASH = "persistentLoginHash";
    // 요청 하나에 "이 요청의 주인은 이 사람"이라고 붙여 둘 때 쓰는 이름표예요.
    // 클래스 이름을 앞에 붙여서 다른 이름과 겹치지 않게 했어요. private 이라 이 파일 안에서만 써요.
    private static final String AUTHENTICATED = LoginSession.class.getName() + ".principal";

    // 생성자를 private 으로 막아서 "new LoginSession()" 으로 객체를 만들지 못하게 해요.
    private LoginSession() {}

    // 요청 하나에 붙여 두는 "지금 이 요청을 보낸 사람" 정보예요. 칸은 다섯이에요.
    // - userId: 회원 번호
    // - version: 로그인 판 번호 (SESSION_VERSION 과 같은 뜻)
    // - deviceHash: 로그인 유지 기기 열쇠의 해시. 유지를 켜지 않았으면 null
    // - session: 서버에 있는 번호표. 번호표 없이 기기 열쇠만으로 들어온 요청이면 null
    // - renewalDue: 기기 열쇠의 만료일을 뒤로 미룰 때가 됐는지
    // 원래 영어 주석의 뜻: 이 요청에서 "누구인지"를 못 박아 둔 것이에요. 번호표(HttpSession)가
    // 없는 읽기 전용 조회(1분마다 몰래 확인하는 요청)도 이 정보로 사람을 알 수 있어요.
    public record Principal(Long userId, int version, String deviceHash, HttpSession session, boolean renewalDue) {}

    // ------------------------------------------------------------------------------
    // authenticate: 이 요청의 주인을 붙여 두기
    // ------------------------------------------------------------------------------
    // [하는 일] 요청 객체에 Principal 을 붙여 둬요. 이 요청이 끝날 때까지 꺼내 쓸 수 있어요.
    // [언제 불리나요] 문지기(LoginCheckInterceptor)가 "이 사람은 로그인한 사람이 맞다"고 확인한 직후예요.
    // [받는 것] request = 브라우저가 보낸 요청, principal = 확인된 사람 정보
    public static void authenticate(HttpServletRequest request, Principal principal) {
        // 요청에 붙이는 이름표 칸(attribute)에 적어요. 세션과 달리 이 요청이 끝나면 사라져요.
        request.setAttribute(AUTHENTICATED, principal);
    }

    // principal: 이 요청에 붙어 있는 사람 정보를 꺼내요. 문지기가 붙이지 않은 요청이면 null 이에요.
    public static Principal principal(HttpServletRequest request) {
        // 붙여 둔 값을 꺼내요. 칸에는 아무 종류나 들어가서, Principal 로 보겠다고 표시해요.
        return (Principal) request.getAttribute(AUTHENTICATED);
    }

    // ------------------------------------------------------------------------------
    // getUserId: 로그인한 회원 번호 꺼내기
    // ------------------------------------------------------------------------------
    // [하는 일] 요청에 붙어 있는 사람 정보에서 회원 번호를 꺼내요.
    // [언제 불리나요] 누가 로그인한 사람인지 알아야 할 때 컨트롤러들이 불러요.
    // [받는 것] request = 브라우저가 보낸 요청 하나
    // [돌려주는 것] 로그인한 사람이면 회원 번호를, 아니면 null 을 돌려줘요.
    public static Long getUserId(HttpServletRequest request) {
        // 문지기가 붙인 사람 정보를 꺼내요. 세션이 아니라 요청에서 꺼내는 이유는, 번호표 없이
        // 기기 열쇠만으로 들어온 요청도 같은 방법으로 읽을 수 있기 때문이에요.
        Principal principal = principal(request);
        // 사람 정보가 없으면 로그인하지 않은 것이라 null, 있으면 회원 번호를 돌려줘요.
        // (문법) a ? b : c 는 "a 가 맞으면 b, 아니면 c"예요.
        return principal == null ? null : principal.userId();
    }

    // 세션에 적힌 로그인 판 번호를 돌려줘요 (없으면 0).
    // (문법) instanceof Integer version 은 "꺼낸 값이 정수(Integer)인가"를 묻고, 맞으면 그 값을
    // version 이라는 이름으로 바로 쓰게 해 줘요. 아니면 0 을 돌려줘요.
    public static int getSessionVersion(HttpSession session) {
        return session.getAttribute(SESSION_VERSION) instanceof Integer version ? version : 0;
    }

    // ------------------------------------------------------------------------------
    // start: 로그인 시작하기 (번호표 새로 내주기)
    // ------------------------------------------------------------------------------
    // [하는 일] 옛 번호표를 거두고 새 번호표를 만들어서, 회원 정보를 적어 넣어요.
    // [언제 불리나요] 비밀번호나 구글로 로그인이 성공했을 때 SessionIssuer 가 불러요.
    //   기기 열쇠만으로 들어온 사람의 번호표를 다시 만들 때는 LoginActivityInterceptor 도 불러요.
    // [받는 것] request = 요청, userId = 회원 번호, version = 로그인 판 번호,
    //   hash = 기기 열쇠의 해시(로그인 유지를 안 켰으면 null), now = 지금 시각(밀리초)
    public static void start(HttpServletRequest request, Long userId, int version, String hash, long now) {
        // 1단계. 로그인 전에 쓰던 번호표를 먼저 거둬요. 로그인 전의 번호표를 그대로 이어 쓰면,
        // 그 번호표를 미리 알아낸 사람이 로그인 뒤에도 쓸 수 있어서 위험해요.
        // (원래 영어 주석: 로그인 전의 세션 id 를 다시 쓰지 않는다.)
        // getSession(false) 는 "있으면 주고, 없으면 새로 만들지 말고 null"이에요.
        end(request.getSession(false)); // never reuse a pre-authentication id
        // 2단계. 새 번호표를 만들어요. true 는 "없으면 새로 만들어 달라"는 뜻이에요.
        HttpSession session = request.getSession(true);
        // 3단계. 같은 번호표를 다른 요청이 동시에 건드리지 못하게 잠그고, 칸을 채워요.
        // 회원 번호(USER_ID)를 맨 마지막에 적어요. 다른 칸이 다 채워진 뒤에야 "로그인한 사람"으로
        // 보이게 하려는 순서예요.
        synchronized (session) {
            session.setAttribute(SESSION_VERSION, version);
            session.setAttribute(LAST_ACTIVE, now);
            session.setAttribute(DEVICE_HASH, hash);
            session.setAttribute(USER_ID, userId);
        }
    }

    // ------------------------------------------------------------------------------
    // end: 로그인 끝내기 (번호표 거두기)
    // ------------------------------------------------------------------------------
    // [하는 일] 번호표를 무효로 만들어요. 그 번호표로는 더 이상 로그인한 사람으로 보이지 않아요.
    // [언제 불리나요] 로그아웃, 비밀번호 변경, 오래 안 써서 끝날 때, 문지기가 이상하다고 판단할 때예요.
    // [받는 것] session = 거둘 번호표. null 이면(번호표가 없으면) 아무것도 안 해요.
    public static void end(HttpSession session) {
        // 번호표가 있을 때만 거둬요.
        if (session != null) {
            // 다른 요청이 같은 번호표를 동시에 쓰고 있지 않을 때 거두도록 잠가요.
            synchronized (session) {
                // invalidate 가 번호표를 무효로 만드는 줄이에요.
                // 이미 무효인 번호표에 또 하면 IllegalStateException 이 나는데, 동시에 로그아웃했거나
                // 서버가 시간이 지나 먼저 거둔 경우라서 그냥 넘어가요.
                // (원래 영어 주석: 동시에 로그아웃했거나 서버가 만료시킨 경우.)
                try { session.invalidate(); }
                catch (IllegalStateException alreadyInvalid) { /* concurrent logout / container expiry */ }
            }
        }
    }
}
