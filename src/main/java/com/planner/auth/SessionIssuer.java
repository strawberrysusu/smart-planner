package com.planner.auth;

import java.time.Clock;
import com.planner.user.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

final class SessionIssuer {
    private SessionIssuer() {}

    static boolean anonymous(HttpServletRequest request, PersistentLoginService devices) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            synchronized (session) {
                try { if (session.getAttribute(LoginSession.USER_ID) != null) return false; }
                catch (IllegalStateException expired) { return false; }
            }
        }
        String presented = PersistentLoginService.presented(request);
        return presented == null || devices.valid(PersistentLoginService.hash(presented)) == null;
    }

    static void start(User user, boolean rememberMe, HttpServletRequest httpRequest, HttpServletResponse response,
            PersistentLoginService devices, Clock clock) {
        HttpSession previous = httpRequest.getSession(false);
        String previousHash = null;
        if (previous != null) {
            synchronized (previous) {
                try { previousHash = (String) previous.getAttribute(LoginSession.DEVICE_HASH); }
                catch (IllegalStateException expired) { /* the presented cookie is still revoked below */ }
            }
        }
        String presented = PersistentLoginService.presented(httpRequest);
        String token = devices.replace(user, rememberMe, previousHash,
                PersistentLoginService.hash(presented));
        LoginSession.start(httpRequest, user.getId(), user.getSessionVersion(), PersistentLoginService.hash(token), clock.millis());
        if (token != null || presented != null || previousHash != null) devices.writeCookie(httpRequest, response, token);
    }
}
