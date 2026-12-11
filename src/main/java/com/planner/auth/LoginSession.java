package com.planner.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

public final class LoginSession {
    public static final String USER_ID = "userId";
    public static final String SESSION_VERSION = "sessionVersion";
    public static final String LAST_ACTIVE = "lastActiveAt";
    public static final String PENDING_VERSION = "pendingSessionVersion";
    public static final String DEVICE_HASH = "persistentLoginHash";
    private static final String AUTHENTICATED = LoginSession.class.getName() + ".principal";

    private LoginSession() {}

    /** Pinned identity for this request, also usable by a read-only poll without an HttpSession. */
    public record Principal(Long userId, int version, String deviceHash, HttpSession session, boolean renewalDue) {}

    public static void authenticate(HttpServletRequest request, Principal principal) {
        request.setAttribute(AUTHENTICATED, principal);
    }

    public static Principal principal(HttpServletRequest request) {
        return (Principal) request.getAttribute(AUTHENTICATED);
    }

    public static Long getUserId(HttpServletRequest request) {
        Principal principal = principal(request);
        return principal == null ? null : principal.userId();
    }

    public static int getSessionVersion(HttpSession session) {
        return session.getAttribute(SESSION_VERSION) instanceof Integer version ? version : 0;
    }

    public static void start(HttpServletRequest request, Long userId, int version, String hash, long now) {
        end(request.getSession(false)); // never reuse a pre-authentication id
        HttpSession session = request.getSession(true);
        synchronized (session) {
            session.setAttribute(SESSION_VERSION, version);
            session.setAttribute(LAST_ACTIVE, now);
            session.setAttribute(DEVICE_HASH, hash);
            session.setAttribute(USER_ID, userId);
        }
    }

    public static void end(HttpSession session) {
        if (session != null) {
            synchronized (session) {
                try { session.invalidate(); }
                catch (IllegalStateException alreadyInvalid) { /* concurrent logout / container expiry */ }
            }
        }
    }
}
