package com.planner.config;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

import org.springframework.web.servlet.HandlerInterceptor;

import com.planner.auth.LoginSession;
import com.planner.user.UserRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

// 문지기 2: 로그인한 사람인지 확인한다. 아니면 컨트롤러까지 보내지 않고 401 로 돌려보낸다.
// 로그인한 세션이어도 아래 둘 중 하나면 그 세션을 끝내고 401 로 돌려보낸다 (독립 리뷰 A4·C2·D5)
// 1. 사람이 마지막으로 무언가를 한 뒤 30분이 지남.
//    종 버튼은 1분마다 알림을 조회하는데, 이 조회도 "요청"이라서 예전에는 창을 띄워 두기만 하면 로그인이 영영 풀리지 않았다.
//    이제 화면은 사람이 누르지 않은 요청에 X-Planner-Background 머리글을 붙이고, 그런 요청은 "마지막으로 한 시각"을 바꾸지 않는다
// 2. 세션에 적힌 로그인 판 번호가 DB 와 다름 = 그 뒤에 다른 곳에서 비밀번호를 바꿈 (또는 회원이 지워짐)
public class LoginCheckInterceptor implements HandlerInterceptor {

    // 화면이 "사람이 누르지 않은 요청"(종 버튼의 1분 조회 등)에 붙이는 머리글 (frontend/src/api.ts 와 같아야 한다)
    public static final String BACKGROUND_HEADER = "X-Planner-Background";
    // 세션이 끝났을 때의 답에 붙이는 이름. 화면은 이것을 보고 서버가 보낸 까닭 문장을 로그인 화면에 보여 준다
    public static final String SESSION_ENDED = "SESSION_ENDED";

    private final UserRepository userRepository;
    private final Clock clock;
    // 사람이 아무것도 하지 않아도 되는 시간 (server.servlet.session.timeout, 30분)
    private final Duration idleLimit;

    public LoginCheckInterceptor(UserRepository userRepository, Clock clock, Duration idleLimit) {
        this.userRepository = userRepository;
        this.clock = clock;
        this.idleLimit = idleLimit;
    }

    // 컨트롤러보다 먼저 실행된다. true 면 통과, false 면 여기서 끝
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        Long userId = LoginSession.getUserId(request);
        if (userId == null) {
            return refuse(response, "{\"message\":\"로그인이 필요합니다.\"}");
        }
        HttpSession session = request.getSession(false);
        long now = clock.millis();

        // 1. 사람이 마지막으로 무언가를 한 뒤 30분이 지났으면 끝낸다
        Object lastActive = session.getAttribute(LoginSession.LAST_ACTIVE);
        if (lastActive instanceof Long last && now - last > idleLimit.toMillis()) {
            long minutes = Math.max(1, idleLimit.toMinutes());
            return end(session, response, minutes + "분 동안 쓰지 않아서 로그아웃되었습니다. 다시 로그인해 주세요.");
        }

        // 2. 로그인 판 번호가 DB 와 다르면 끝낸다. 이 세션이 지금 비밀번호를 바꾸는 중이면 "곧 바뀔 번호"도 맞는 것으로 본다
        //    (바꾸기가 DB 에 저장된 뒤 세션에 새 번호를 적기 전의 아주 짧은 틈에, 같은 브라우저의 다른 탭 요청이 오는 경우)
        Optional<Integer> dbVersion = userRepository.findSessionVersion(userId);
        Object pending = session.getAttribute(LoginSession.PENDING_VERSION);
        if (dbVersion.isEmpty()) {
            return end(session, response, "로그인이 필요합니다.");
        }
        int current = dbVersion.get();
        if (current != LoginSession.getSessionVersion(session) && !(pending instanceof Integer p && p == current)) {
            return end(session, response, "다른 곳에서 비밀번호가 바뀌어서 로그아웃되었습니다. 새 비밀번호로 다시 로그인해 주세요.");
        }

        // 사람이 누른 요청이면 "마지막으로 한 시각"을 지금으로 바꾼다. 종 버튼의 1분 조회 같은 요청은 바꾸지 않는다
        if (request.getHeader(BACKGROUND_HEADER) == null || lastActive == null) {
            session.setAttribute(LoginSession.LAST_ACTIVE, now);
        }
        return true;
    }

    // 세션을 끝내고 401. code 를 붙여서 화면이 까닭 문장을 그대로 보여 주게 한다
    private boolean end(HttpSession session, HttpServletResponse response, String message) throws Exception {
        session.invalidate();
        return refuse(response, "{\"message\":\"" + message + "\",\"code\":\"" + SESSION_ENDED + "\"}");
    }

    private boolean refuse(HttpServletResponse response, String json) throws Exception {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(json);
        return false;
    }

}
