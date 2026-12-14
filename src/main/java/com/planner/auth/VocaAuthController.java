package com.planner.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/auth/voca")
public class VocaAuthController {
    private final VocaCodeStore codes;
    private final byte[] secret;

    public VocaAuthController(VocaCodeStore codes, @Value("${VOCA_SSO_SECRET:}") String secret) {
        this.codes = codes;
        this.secret = secret.strip().length() < 32 ? null : secret.getBytes(StandardCharsets.UTF_8);
    }

    record Authorization(JsonNode challenge) {
        @Override public String toString() { return "Authorization[redacted]"; }
    }
    record Exchange(JsonNode code, JsonNode verifier) {
        @Override public String toString() { return "Exchange[redacted]"; }
    }
    record Code(String code) {
        @Override public String toString() { return "Code[redacted]"; }
    }

    @PostMapping("/authorize")
    public Code authorize(@RequestBody Authorization body, HttpServletRequest request) {
        requireEnabled();
        return new Code(codes.issue(LoginSession.principal(request), request.getSession(false), text(body.challenge())));
    }

    @PostMapping("/exchange")
    public VocaCodeStore.Identity exchange(@RequestBody Exchange body, HttpServletRequest request) {
        requireEnabled();
        var clients = request.getHeaders("X-Voca-Client");
        if (!clients.hasMoreElements() || !MessageDigest.isEqual(secret, clients.nextElement().getBytes(StandardCharsets.UTF_8))
                || clients.hasMoreElements()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "서버 인증에 실패했습니다.");
        }
        return codes.redeem(text(body.code()), text(body.verifier()));
    }

    private void requireEnabled() {
        if (secret == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "단어 학습 연동이 설정되지 않았습니다.");
    }

    private static String text(JsonNode value) {
        return value != null && value.isString() ? value.stringValue() : "";
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<MessageResponse> malformed() {
        return ResponseEntity.badRequest().body(new MessageResponse("연동 요청 형식이 올바르지 않습니다."));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<MessageResponse> error(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode()).body(new MessageResponse(ex.getReason()));
    }
}
