package com.planner.auth;

import java.time.Clock;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.user.User;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/auth/email-login")
public class EmailLoginController {
    private static final String DISABLED = "메일 발송이 설정되지 않아 이메일 로그인을 사용할 수 없습니다.";
    private static final String ENABLED = "이메일로 인증번호를 받을 수 있습니다.";
    private static final String REQUESTED = "가입된 이메일이라면 인증번호를 보내드립니다. 10분 안에 입력해 주세요.";
    private static final String INVALID_CODE = "인증번호가 올바르지 않거나 만료되었습니다. 5회 실패하면 다시 요청해 주세요.";
    private static final String TOO_MANY = "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.";

    private final EmailLoginService logins;
    private final PersistentLoginService devices;
    private final Clock clock;

    public EmailLoginController(EmailLoginService logins, PersistentLoginService devices, Clock clock) {
        this.logins = logins;
        this.devices = devices;
        this.clock = clock;
    }

    record Config(boolean enabled, String message) {}
    record Request(String email) {
        @Override public String toString() { return "EmailLoginRequest"; }
    }
    record Verification(String email, String code, Boolean rememberMe) {
        @Override public String toString() { return "EmailLoginVerification"; }
    }

    @GetMapping("/config")
    public Config config() {
        boolean enabled = logins.enabled();
        return new Config(enabled, enabled ? ENABLED : DISABLED);
    }

    @PostMapping("/request")
    public ResponseEntity<MessageResponse> request(@RequestBody(required = false) Request body, HttpServletRequest request) {
        if (!logins.enabled()) return response(503, DISABLED);
        String email = normalize(body == null ? null : body.email());
        if (email == null) return response(400, "이메일 형식을 확인해 주세요.");
        if (!logins.request(email, request.getRemoteAddr())) return response(429, TOO_MANY);
        return response(200, REQUESTED);
    }

    @PostMapping("/verify")
    public ResponseEntity<?> verify(@RequestBody(required = false) Verification body, HttpServletRequest request,
            HttpServletResponse response) {
        if (!logins.enabled()) return response(503, DISABLED);
        String email = normalize(body == null ? null : body.email());
        if (email == null) return response(400, "이메일 형식을 확인해 주세요.");
        if (body.code() == null || !body.code().matches("[0-9]{6}")) return response(400, INVALID_CODE);
        User user = logins.verify(email, body.code());
        if (user == null) return response(400, INVALID_CODE);
        if (user.isDeletionPending()) {
            return RecoveryTicket.offer(user, Boolean.TRUE.equals(body.rememberMe()), request, devices, clock);
        }
        SessionIssuer.start(user, Boolean.TRUE.equals(body.rememberMe()), request, response, devices, clock);
        return ResponseEntity.ok(UserResponse.from(user));
    }

    private static String normalize(String email) {
        if (email == null || email.trim().length() > 100 || !SignupValidator.looksLikeEmail(email.trim())) return null;
        return AuthService.normalizeEmail(email);
    }

    private static ResponseEntity<MessageResponse> response(int status, String message) {
        return ResponseEntity.status(status).body(new MessageResponse(message));
    }
}
