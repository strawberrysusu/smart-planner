package com.planner.auth;

import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.planner.config.AccountMatchInterceptor;
import com.planner.user.User;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

record RecoveryTicket(String token, Long userId, int version, boolean rememberMe, long expiresAt) implements Serializable {
    private static final String KEY = RecoveryTicket.class.getName();
    private static final long TTL = Duration.ofMinutes(5).toMillis();
    private static final SecureRandom RANDOM = new SecureRandom();

    @Override public String toString() { return "RecoveryTicket [redacted]"; }

    record Prompt(String code, String message, String recoveryTicket, String scheduledFor) {
        @Override public String toString() { return "RecoveryPrompt [redacted]"; }
    }

    static ResponseEntity<?> offer(User user, boolean rememberMe, HttpServletRequest request,
            PersistentLoginService devices, Clock clock) {
        LocalDateTime deadline = user.getDeletionScheduledFor();
        if (deadline == null || !LocalDateTime.now(clock).isBefore(deadline)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(new CodeMessageResponse(
                    "탈퇴 취소 기한이 지났어요.", "ACCOUNT_RECOVERY_CLOSED"));
        }
        HttpSession session = request.getSession();
        synchronized (session) {
            if (!canRecover(request, devices)) return accountChanged();
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            try {
                session.setAttribute(KEY, new RecoveryTicket(token, user.getId(), user.getSessionVersion(), rememberMe,
                        clock.millis() + TTL));
            } catch (IllegalStateException expired) {
                return accountChanged();
            }
            return ResponseEntity.status(HttpStatus.CONFLICT).cacheControl(CacheControl.noStore()).body(new Prompt(
                    "ACCOUNT_RECOVERY_REQUIRED", "탈퇴 신청을 취소하고 계정을 복구하시겠어요?", token, deadline.toString()));
        }
    }

    static boolean canRecover(HttpServletRequest request, PersistentLoginService devices) {
        return request.getHeader(AccountMatchInterceptor.HEADER) == null && SessionIssuer.anonymous(request, devices);
    }

    static ResponseEntity<CodeMessageResponse> accountChanged() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new CodeMessageResponse(
                "다른 탭에서 계정이 바뀌었습니다. 화면을 다시 불러옵니다.", "ACCOUNT_CHANGED"));
    }

    // 확인을 기다리는 동안에도 익명 세션이다. 같은 세션의 새 요청이 이전 확인을 대체한다.
    static RecoveryTicket take(HttpSession session, String token, Clock clock) {
        if (token == null || token.length() != 43) return null;
        try {
            if (!(session.getAttribute(KEY) instanceof RecoveryTicket ticket) || clock.millis() >= ticket.expiresAt()
                    || !MessageDigest.isEqual(ticket.token().getBytes(StandardCharsets.US_ASCII),
                            token.getBytes(StandardCharsets.UTF_8))) return null;
            session.removeAttribute(KEY);
            return ticket;
        } catch (IllegalStateException expired) {
            return null;
        }
    }
}
