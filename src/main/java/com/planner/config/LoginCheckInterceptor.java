// ====================================================================================
// 이 파일 한눈에 보기: LoginCheckInterceptor.java
// ====================================================================================
// [한마디로]
// 문지기 2번이에요. /api 로 오는 요청을 보낸 사람이 로그인한 사람인지 확인하고, 로그인한 사람이면
// "이 요청의 주인은 몇 번 회원이에요"라는 표를 요청에 붙여 줘요. 가게 입구에서 회원 번호표를
// 확인하는 직원 같은 거예요. 번호표(세션)가 없어도 "이 기기에서 로그인 유지" 쪽지가 유효하면
// 들여보내 줘요.
//
// [왜 필요한가요]
// 이 문지기가 없으면 로그인하지 않은 사람도 남의 일정을 부를 수 있어요.
// 또 오래 쓰지 않은 세션을 끝내고, 다른 곳에서 비밀번호가 바뀐 로그인을 끝내는 일도 여기서 해요.
//
// [사이트에서 언제 실행되나요]
// 화면이 /api 로 시작하는 주소(가입, 로그인, Google 공개 주소 제외)로 요청을 보낼 때마다 도세요.
// WebConfig 가 이 문지기를 2번으로 세워 둬요. Google 계정 연결용 nonce 요청에서는
// WebConfig 의 googleLinkGuard 가 이 문지기를 직접 불러요.
//
// [앞뒤로 이어지는 파일]
// WebConfig(세움) → 이 파일 → LoginSession(요청에 "이 요청의 주인" 표를 붙임)
// → 이어서 AccountMatchInterceptor(문지기 3), LoginActivityInterceptor(문지기 4)
// 회원 장부는 UserRepository, 기기 쪽지는 PersistentLoginService 에게 물어봐요.
//
// [이 파일에 나오는 낯선 말]
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - 이 기기에서 로그인 유지: 로그인 화면의 체크 칸이에요. 체크하면 브라우저를 닫아도 기기에
//   남은 쪽지(쿠키)로 다시 로그인된 상태가 돼요. 서버는 쪽지 내용을 해시(되돌릴 수 없게 바꾼
//   값)로 바꿔서 장부와 맞춰 봐요.
// - 상태 코드 401: 로그인이 필요해요. 409: 이미 있는 것과 부딪혀요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"message":"..."} 처럼 이름과 값을 짝지어 적어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.config 폴더(패키지)에 있어요. 서버 전체에 걸린 설정과 문지기를 모아 둔 곳이에요.
package com.planner.config;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock, Duration: 지금 시각을 알려 주는 시계와 "30분" 같은 시간의 길이
// - HandlerInterceptor: "문지기가 되려면 갖춰야 할 약속" (이 파일의 클래스가 따라요)
// - LoginSession, Principal: 세션에 적는 이름들과 "이 요청의 주인" 표를 모아 둔 곳
// - PersistentLogin, PersistentLoginService: "이 기기에서 로그인 유지" 쪽지 한 장과 그것을 맡는 곳
// - UserRepository: 회원 장부에서 회원 정보를 꺼내 오는 담당
import java.time.Clock;
import java.time.Duration;

import org.springframework.web.servlet.HandlerInterceptor;

import com.planner.auth.LoginSession;
import com.planner.auth.LoginSession.Principal;
import com.planner.auth.PersistentLogin;
import com.planner.auth.PersistentLoginService;
import com.planner.user.UserRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

// 로그인한 사람의 요청인지 확인하는 문지기 2번이에요.
//
// implements HandlerInterceptor: "이 클래스는 문지기다"라는 약속이에요.
// 스프링은 요청이 컨트롤러에 닿기 전에 이 클래스의 preHandle 을 불러요.
// WebConfig 가 이 문지기를 등록해야 비로소 일을 해요.
public class LoginCheckInterceptor implements HandlerInterceptor {
    // 화면이 "사람이 누른 요청이 아니에요"라는 뜻으로 붙이는 머리글 이름이에요.
    // 이 파일에서는 쓰지 않고, LoginActivityInterceptor 가 가져다 써요.
    // 값은 frontend/src/api.ts 에서 붙이는 이름과 같아야 해요.
    public static final String BACKGROUND_HEADER = "X-Planner-Background";
    // "세션이 끝났어요"를 알리는 응답 속 이름표예요. 화면(frontend/src/api.ts)도 같은 글자를 써서
    // 이 이름표가 있으면 서버가 보낸 까닭 문장을 로그인 화면에 보여 줘요.
    public static final String SESSION_ENDED = "SESSION_ENDED";
    // 화면에 보여 줄 안내 문장들이에요. (문법) static final 은 "하나만 두고, 바꿀 수 없다"는 뜻이에요.
    private static final String LOGIN_REQUIRED = "로그인이 필요합니다.";
    private static final String LOGIN_ACCESS_CHANGED = "비밀번호가 변경되었거나 아이디 연동이 해제되어 로그아웃되었습니다. 다시 로그인해 주세요.";

    // 회원 장부 담당. 세션에 적힌 회원의 "로그인 판 번호"를 장부에서 읽어 올 때 써요.
    private final UserRepository users;
    // "이 기기에서 로그인 유지" 쪽지를 확인하는 곳이에요.
    private final PersistentLoginService devices;
    // 지금 시각을 알려 주는 시계예요. 마지막으로 쓴 때로부터 얼마나 지났는지 잴 때 써요.
    private final Clock clock;
    // 아무것도 하지 않아도 되는 최대 시간이에요. 설정 파일에서 읽은 30분이 들어와요.
    private final Duration idleLimit;

    // 생성자예요. WebConfig 가 이 문지기를 만들 때 필요한 것들을 넘겨 줘요.
    public LoginCheckInterceptor(UserRepository users, PersistentLoginService devices, Clock clock, Duration idleLimit) {
        this.users = users;
        this.devices = devices;
        this.clock = clock;
        this.idleLimit = idleLimit;
    }

    // ------------------------------------------------------------------------------
    // preHandle: 로그인 확인
    // ------------------------------------------------------------------------------
    // [하는 일] 요청의 주인이 누구인지 찾아서 요청에 표를 붙이고 통과시키거나,
    //   로그인이 안 됐거나 끝났으면 401 로 막아요.
    // [언제 불리나요] /api 로 오는 요청마다 컨트롤러보다 먼저 스프링이 불러요.
    // [받는 것] request = 요청, response = 응답, handler = 이 요청을 맡을 메서드(여기서는 쓰지 않아요)
    // [돌려주는 것] true 면 다음 문지기로 보내요. false 면 여기서 끝나고, 이미 응답에 적힌 오류가
    //   브라우저로 가요.
    //
    // [세 갈래로 나뉘어요]
    //   가) 세션(번호표)이 있고 로그인한 기록이 있다 → 아래 여러 검사를 거쳐요
    //   나) 세션이 없다 → 기기 쪽지(로그인 유지)가 유효한지 봐요
    //   다) 둘 다 아니다 → 401 "로그인이 필요합니다."
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 1단계. 브라우저가 들고 온 "이 기기에서 로그인 유지" 쪽지를 꺼내서 해시(되돌릴 수 없게 바꾼 값)로 만들어요.
        // 쪽지가 없거나 모양이 이상하면 null 이에요. 장부에는 쪽지 원본이 아니라 해시만 남겨 두기 때문이에요.
        String presentedHash = PersistentLoginService.hash(PersistentLoginService.presented(request));
        // 2단계. 이 요청에 딸린 세션을 찾아요. getSession(false) 는 없으면 새로 만들지 않고 null 을 줘요.
        HttpSession session = request.getSession(false);
        if (session != null) {
            // synchronized 는 "한 번에 한 요청만 이 세션을 만지게 한다"는 뜻이에요.
            // 같은 사람의 요청이 동시에 여러 개 올 때 세션 내용이 뒤섞이지 않게 하려는 거예요.
            synchronized (session) {
                // 3단계. 세션에 적힌 회원 번호를 읽어요. 없으면 null 이에요.
                // 세션이 이미 끝나 있으면 읽다가 IllegalStateException 이 나서, 로그인이 끝났다고 알려요.
                // (문법) try { ... } catch (...) { ... } 는 "시도해 보고, 문제가 생기면 이쪽으로"예요.
                Long id;
                try { id = (Long) session.getAttribute(LoginSession.USER_ID); }
                catch (IllegalStateException invalid) { return refuse(response, LOGIN_REQUIRED, true); }
                if (id != null) {
                    // 이 세션이 어느 기기 쪽지에 묶여 있는지(로그인 유지로 로그인했을 때만 있고, 아니면 null)와
                    // 세션에 적힌 "로그인 판 번호"를 꺼내요. 비밀번호가 바뀌면 이 번호가 1 올라가요.
                    String bound = (String) session.getAttribute(LoginSession.DEVICE_HASH);
                    int version = LoginSession.getSessionVersion(session);
                    // Never splice a cookie for another device/account into this session.
                    // Never splice a cookie for another device/account into this session.
                    // 다른 기기나 다른 계정의 쪽지를 이 세션에 끼워 맞추지 않아요.
                    // 쪽지가 있는데 세션에 묶인 쪽지와 다르고, (세션이 쪽지에 묶여 있거나 그 쪽지가 장부에서
                    // 유효하면) 어느 쪽이 진짜 주인인지 알 수 없는 상황이에요.
                    if (presentedHash != null && !presentedHash.equals(bound)
                            && (bound != null || devices.valid(presentedHash) != null)) {
                        // A valid persistent cookie must not silently survive a different session-only account's logout.
                        // End only the ambiguous short session. A fresh /me can resolve the current device identity.
                        // A valid persistent cookie must not silently survive a different session-only account's logout.
                        // End only the ambiguous short session. A fresh /me can resolve the current device identity.
                        // 유효한 로그인 유지 쪽지가, 쪽지 없이 세션만으로 로그인한 다른 계정의 로그아웃을
                        // 조용히 넘어서 살아남으면 안 돼요. 그래서 애매한 짧은 세션만 끝내고 409 로 돌려보내요.
                        // 화면은 409 를 받으면 /api/auth/me 를 다시 불러서 지금 기기의 주인이 누구인지 새로 알아내요.
                        LoginSession.end(session);
                        return AccountMatchInterceptor.accountChanged(response);
                    }
                    // 4단계. 마지막으로 쓴 때(밀리초 숫자)를 꺼내서 쉬는 시간이 한계를 넘었는지 봐요.
                    // (문법) last instanceof Long at 는 "last 가 Long 이면 at 이라는 이름으로 쓴다"예요.
                    // 두 번째 줄은 세션-only 로그인이거나, 기기 쪽지가 이 세션의 것과 다를 때만
                    // 오래 쉰 세션을 끝낸다는 뜻이에요. 쪽지가 맞으면 아래에서 새 세션으로 이어 가요.
                    Object last = session.getAttribute(LoginSession.LAST_ACTIVE);
                    boolean idle = last instanceof Long at && clock.millis() - at >= idleLimit.toMillis();
                    if (idle && (bound == null || !bound.equals(presentedHash))) {
                        LoginSession.end(session);
                        return refuse(response, Math.max(1, idleLimit.toMinutes()) + "분 동안 쓰지 않아서 로그아웃되었습니다. 다시 로그인해 주세요.", true);
                    }
                    // 5단계. 이 로그인이 아직 유효한지 확인해요. 두 경우로 갈려요.
                    // renewalDue 는 "기기 쪽지의 기한을 늘릴 때가 됐나"예요. 늘리는 일은 문지기 4가 해요.
                    boolean renewalDue = false;
                    if (bound != null) {
                        // A restored session never outlives the device's revocation or password version.
                        // A restored session never outlives the device's revocation or password version.
                        // 쪽지로 되살린 세션은 그 기기 쪽지가 취소되거나 비밀번호가 바뀌면 더 이어지지 않아요.
                        // 장부에서 쪽지가 사라졌거나, 주인 회원이 다르거나, 로그인 판 번호가 다르면 끝내요.
                        PersistentLogin device = devices.valid(bound);
                        if (device == null || !id.equals(device.userId()) || version != device.sessionVersion()) {
                            LoginSession.end(session);
                            return refuse(response, LOGIN_REQUIRED, true);
                        }
                        renewalDue = devices.renewalDue(device);
                    } else {
                        // 쪽지 없이 세션만으로 로그인한 경우예요. 장부에서 회원의 최신 로그인 판 번호를 읽어
                        // 세션의 번호와 맞춰 봐요. orElse(null) 은 회원이 사라졌으면 null 로 두라는 뜻이에요.
                        // 회원이 사라졌으면 "로그인이 필요합니다", 번호가 다르면 이전 로그인 권한이 만료된 거예요.
                        // 단, 바로 이 세션에서 비밀번호를 바꾸는 중이라 "곧 바뀔 번호"(PENDING_VERSION)를
                        // 적어 둔 경우는 통과시켜요.
                        Integer current = users.findSessionVersion(id).orElse(null);
                        if (current == null || (version != current && !current.equals(session.getAttribute(LoginSession.PENDING_VERSION)))) {
                            LoginSession.end(session);
                            return refuse(response, current == null ? LOGIN_REQUIRED : LOGIN_ACCESS_CHANGED, true);
                        }
                    }
                    // 6단계. 쉬는 시간이 넘었지만 기기 쪽지가 맞는 경우예요. 낡은 세션은 끝내요.
                    // 아래 표에 세션 대신 null 을 적어서, 문지기 4가 새 세션을 만들어요.
                    if (idle) LoginSession.end(session);
                    // 7단계. "이 요청의 주인은 id 번 회원이에요" 표를 요청에 붙이고 통과시켜요.
                    // 이후 컨트롤러는 LoginSession.getUserId 로 이 표에서 회원 번호를 읽어요.
                    LoginSession.authenticate(request, new Principal(id, version, bound, idle ? null : session, renewalDue));
                    return true;
                }
            }
        }
        // 세션이 없거나, 있어도 로그인한 기록이 없는 경우예요. (예: 브라우저를 닫았다 다시 연 기기)
        // 기기 쪽지가 장부에서 유효한지 봐요. valid 가 null 을 돌려주면 유효한 쪽지가 없다는 뜻이에요.
        // 그러면 401 이에요. 끝난 세션이 아니라 처음부터 로그인이 안 된 것이라서 마지막 값은 false 예요.
        PersistentLogin device = devices.valid(presentedHash);
        if (device == null) return refuse(response, LOGIN_REQUIRED, false);
        // 쪽지가 유효하면 장부에 적힌 회원을 이 요청의 주인으로 삼아요. 세션 자리는 null 이에요.
        // (아직 세션이 없다는 뜻이고, 문지기 4가 사람이 직접 한 요청이면 새 세션을 만들어요.)
        LoginSession.authenticate(request, new Principal(device.userId(), device.sessionVersion(), presentedHash, null, devices.renewalDue(device)));
        return true;
    }

    // ------------------------------------------------------------------------------
    // refuse: 401 로 돌려보내기
    // ------------------------------------------------------------------------------
    // [하는 일] 응답에 401(로그인이 필요해요)과 안내 문장을 써 넣고 false 를 돌려줘요.
    // [언제 불리나요] 이 파일의 preHandle 이 막을 때, 그리고 LoginActivityInterceptor 도 불러요.
    // [받는 것] message = 화면에 보여 줄 문장, ended = 이미 로그인했던 세션이 끝났는지 여부
    // [돌려주는 것] 늘 false 예요. preHandle 이 이 값을 그대로 돌려주면 요청이 여기서 끝나요.
    //
    // 응답은 {"message":"..."} 모양이고, ended 가 true 면 {"message":"...","code":"SESSION_ENDED"}
    // 로 "세션이 끝났어요" 이름표가 더해져요. 화면은 이 이름표가 있을 때 그 문장을 로그인 화면에 보여 줘요.
    static boolean refuse(HttpServletResponse response, String message, boolean ended) throws Exception {
        // 401 번호를 달고, 내용이 JSON 이며 글자는 UTF-8(한글이 깨지지 않는 방식)이라고 적어요.
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        // 본문을 직접 글자로 이어 붙여 써요. 글자 속의 큰따옴표는 앞에 역슬래시를 붙이는 자바 표기로 적었어요.
        response.getWriter().write("{\"message\":\"" + message + "\"" + (ended ? ",\"code\":\"" + SESSION_ENDED + "\"" : "") + "}");
        return false;
    }
}
