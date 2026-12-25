package com.planner.auth;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/auth/password-reset")
public class PasswordResetController {
    private static final String DISABLED = "메일 발송이 설정되지 않아 비밀번호 재설정을 사용할 수 없습니다.";
    private final PasswordResetService resets;
    private final LoginAttemptLimiter attempts;

    public PasswordResetController(PasswordResetService resets, LoginAttemptLimiter attempts) {
        this.resets = resets;
        this.attempts = attempts;
    }

    record Config(boolean enabled, String message) {}
    record Request(String email) {
        @Override public String toString() { return "PasswordResetRequest"; }
    }
    record Confirmation(String email, String code, String newPassword) {
        @Override public String toString() { return "PasswordResetConfirmation"; }
    }

    @GetMapping("/config")
    public Config config() {
        boolean enabled = resets.enabled();
        return new Config(enabled, enabled ? "이메일로 인증번호를 받을 수 있습니다." : DISABLED);
    }

    @PostMapping("/request")
    public ResponseEntity<MessageResponse> request(@RequestBody(required = false) Request body, HttpServletRequest request) {
        if (!resets.enabled()) return response(503, DISABLED);
        String email = normalize(body == null ? null : body.email());
        if (email == null) return response(400, "이메일 형식을 확인해 주세요.");
        if (!resets.request(email, request.getRemoteAddr())) {
            return response(429, "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.");
        }
        return response(200, "비밀번호를 재설정할 수 있는 계정에만 인증번호를 보내드립니다. 10분 안에 입력해 주세요.");
    }

    @PostMapping("/confirm")
    public ResponseEntity<MessageResponse> confirm(@RequestBody(required = false) Confirmation body) {
        if (!resets.enabled()) return response(503, DISABLED);
        String email = normalize(body == null ? null : body.email());
        if (email == null) return response(400, "이메일 형식을 확인해 주세요.");
        String error = SignupValidator.passwordError(body.newPassword());
        if (error != null) return response(400, error);
        if (body.code() == null || !body.code().matches("[0-9]{6}")
                || !resets.confirm(email, body.code(), body.newPassword())) {
            return response(400, "인증번호가 올바르지 않거나 만료되었습니다. 5회 실패하면 다시 요청해 주세요.");
        }
        attempts.passwordReset(email);
        return response(200, "비밀번호를 변경했습니다. 새 비밀번호로 로그인해 주세요.");
    }

    private static String normalize(String email) {
        if (email == null || email.trim().length() > 100 || !SignupValidator.looksLikeEmail(email.trim())) return null;
        return AuthService.normalizeEmail(email);
    }

    private static ResponseEntity<MessageResponse> response(int status, String message) {
        return ResponseEntity.status(status).body(new MessageResponse(message));
    }
}
