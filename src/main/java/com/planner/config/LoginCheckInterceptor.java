package com.planner.config;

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

public class LoginCheckInterceptor implements HandlerInterceptor {
    public static final String BACKGROUND_HEADER = "X-Planner-Background";
    public static final String SESSION_ENDED = "SESSION_ENDED";
    private static final String LOGIN_REQUIRED = "로그인이 필요합니다.";
    private static final String LOGIN_ACCESS_CHANGED = "비밀번호가 변경되었거나 아이디 연동이 해제되어 로그아웃되었습니다. 다시 로그인해 주세요.";

    private final UserRepository users;
    private final PersistentLoginService devices;
    private final Clock clock;
    private final Duration idleLimit;

    public LoginCheckInterceptor(UserRepository users, PersistentLoginService devices, Clock clock, Duration idleLimit) {
        this.users = users;
        this.devices = devices;
        this.clock = clock;
        this.idleLimit = idleLimit;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String presentedHash = PersistentLoginService.hash(PersistentLoginService.presented(request));
        HttpSession session = request.getSession(false);
        if (session != null) {
            synchronized (session) {
                Long id;
                try { id = (Long) session.getAttribute(LoginSession.USER_ID); }
                catch (IllegalStateException invalid) { return refuse(response, LOGIN_REQUIRED, true); }
                if (id != null) {
                    String bound = (String) session.getAttribute(LoginSession.DEVICE_HASH);
                    int version = LoginSession.getSessionVersion(session);
                    // Never splice a cookie for another device/account into this session.
                    if (presentedHash != null && !presentedHash.equals(bound)
                            && (bound != null || devices.valid(presentedHash) != null)) {
                        // A valid persistent cookie must not silently survive a different session-only account's logout.
                        // End only the ambiguous short session. A fresh /me can resolve the current device identity.
                        LoginSession.end(session);
                        return AccountMatchInterceptor.accountChanged(response);
                    }
                    Object last = session.getAttribute(LoginSession.LAST_ACTIVE);
                    boolean idle = last instanceof Long at && clock.millis() - at >= idleLimit.toMillis();
                    if (idle && (bound == null || !bound.equals(presentedHash))) {
                        LoginSession.end(session);
                        return refuse(response, Math.max(1, idleLimit.toMinutes()) + "분 동안 쓰지 않아서 로그아웃되었습니다. 다시 로그인해 주세요.", true);
                    }
                    boolean renewalDue = false;
                    if (bound != null) {
                        // A restored session never outlives the device's revocation or password version.
                        PersistentLogin device = devices.valid(bound);
                        if (device == null || !id.equals(device.userId()) || version != device.sessionVersion()) {
                            LoginSession.end(session);
                            return refuse(response, LOGIN_REQUIRED, true);
                        }
                        renewalDue = devices.renewalDue(device);
                    } else {
                        Integer current = users.findSessionVersion(id).orElse(null);
                        if (current == null || (version != current && !current.equals(session.getAttribute(LoginSession.PENDING_VERSION)))) {
                            LoginSession.end(session);
                            return refuse(response, current == null ? LOGIN_REQUIRED : LOGIN_ACCESS_CHANGED, true);
                        }
                    }
                    if (idle) LoginSession.end(session);
                    LoginSession.authenticate(request, new Principal(id, version, bound, idle ? null : session, renewalDue));
                    return true;
                }
            }
        }
        PersistentLogin device = devices.valid(presentedHash);
        if (device == null) return refuse(response, LOGIN_REQUIRED, false);
        LoginSession.authenticate(request, new Principal(device.userId(), device.sessionVersion(), presentedHash, null, devices.renewalDue(device)));
        return true;
    }

    static boolean refuse(HttpServletResponse response, String message, boolean ended) throws Exception {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"message\":\"" + message + "\"" + (ended ? ",\"code\":\"" + SESSION_ENDED + "\"" : "") + "}");
        return false;
    }
}
