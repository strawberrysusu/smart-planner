package com.planner.auth;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@Component
public final class SettingsProof implements HandlerInterceptor {
    private static final String KEY = SettingsProof.class.getName();
    private static final String PASSWORD_VERIFIED = KEY + ".password";
    private static final long TTL = Duration.ofMinutes(10).toMillis();
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    public SettingsProof(Clock clock) { this.clock = clock; }

    record Grant(String token, long ttlMs) {
        @Override public String toString() { return "Grant [redacted]"; }
    }

    private record Access(long userId, int version, long expiresAt, boolean passwordVerified) {}
    private static final class Grants extends LinkedHashMap<String, Access> {}

    Grant issue(LoginSession.Principal actor, boolean passwordVerified) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        HttpSession session = actor.session();
        if (session == null) return null;
        synchronized (session) {
            try {
                if (!current(session, actor)) return null;
            } catch (IllegalStateException expiredSession) {
                return null;
            }
            Grants grants = session.getAttribute(KEY) instanceof Grants existing ? existing : new Grants();
            long now = clock.millis();
            grants.values().removeIf(a -> a.expiresAt() <= now || a.version() != actor.version());
            if (grants.size() >= 32) grants.remove(grants.keySet().iterator().next());
            grants.put(token, new Access(actor.userId(), actor.version(), now + TTL, passwordVerified));
            session.setAttribute(KEY, grants);
            return new Grant(token, TTL);
        }
    }

    private boolean current(HttpSession session, LoginSession.Principal actor) {
        return actor.userId().equals(session.getAttribute(LoginSession.USER_ID))
                && LoginSession.getSessionVersion(session) == actor.version()
                && session.getAttribute(LoginSession.PENDING_VERSION) == null;
    }

    public static boolean passwordVerified(HttpServletRequest request) {
        return Boolean.TRUE.equals(request.getAttribute(PASSWORD_VERIFIED));
    }

    private Access verifiedAccess(LoginSession.Principal actor, String token) {
        if (actor == null || actor.session() == null || token == null || token.length() != 43) return null;
        HttpSession session = actor.session();
        synchronized (session) {
            if (!current(session, actor) || !(session.getAttribute(KEY) instanceof Grants grants)) return null;
            Access access = grants.get(token);
            return access != null && access.userId() == actor.userId() && access.version() == actor.version()
                    && clock.millis() < access.expiresAt() ? access : null;
        }
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("/api/auth/google/pair".equals(request.getAttribute(org.springframework.web.servlet.HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE))
                && ("GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod()))) return true;
        try {
            var access = verifiedAccess(LoginSession.principal(request), request.getHeader("X-Settings-Proof"));
            if (access != null) {
                request.setAttribute(PASSWORD_VERIFIED, access.passwordVerified());
                return true;
            }
        } catch (IllegalStateException expiredSession) {
        }
        response.setStatus(403);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":\"REAUTH_REQUIRED\",\"message\":\"계정 설정을 열려면 본인 확인이 필요합니다.\"}");
        return false;
    }
}
