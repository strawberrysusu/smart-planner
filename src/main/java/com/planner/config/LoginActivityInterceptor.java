package com.planner.config;

import java.time.Clock;

import org.springframework.web.servlet.HandlerInterceptor;

import com.planner.auth.LoginSession;
import com.planner.auth.LoginSession.Principal;
import com.planner.auth.PersistentLoginService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

final class LoginActivityInterceptor implements HandlerInterceptor {
    private final PersistentLoginService devices;
    private final Clock clock;

    LoginActivityInterceptor(PersistentLoginService devices, Clock clock) {
        this.devices = devices;
        this.clock = clock;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        Principal principal = LoginSession.principal(request);
        if (request.getHeader(LoginCheckInterceptor.BACKGROUND_HEADER) != null) {
            // Polls can read with the request-scoped identity; never create a session or refresh either expiry.
            if (principal.session() == null && !("GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod()))) {
                return LoginCheckInterceptor.refuse(response, "로그인이 필요합니다.", true);
            }
            return true;
        }
        String hash = principal.deviceHash();
        String token = PersistentLoginService.presented(request);
        // On success this endpoint clears the old device cookie; never send a competing renewal cookie.
        boolean passwordChange = "PUT".equals(request.getMethod())
                && (request.getContextPath() + "/api/settings/password").equals(request.getRequestURI());
        if (!passwordChange && !(request.getContextPath() + "/api/settings/auto-logout").equals(request.getRequestURI())
                && principal.renewalDue() && hash != null && token != null) {
            if (devices.renew(hash)) devices.writeCookie(request, response, token);
            else if (devices.valid(hash) == null) return LoginCheckInterceptor.refuse(response, "로그인이 필요합니다.", true);
        }
        HttpSession session = principal.session();
        if (session == null) {
            LoginSession.start(request, principal.userId(), principal.version(), hash, clock.millis());
        } else {
            synchronized (session) {
                try { session.setAttribute(LoginSession.LAST_ACTIVE, clock.millis()); }
                catch (IllegalStateException expired) { return LoginCheckInterceptor.refuse(response, "로그인이 필요합니다.", true); }
            }
        }
        return true;
    }
}
