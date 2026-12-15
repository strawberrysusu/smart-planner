package com.planner.auth;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.common.TooManyAttempts;
import com.planner.user.User;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final Clock clock;
    private final PersistentLoginService devices;
    private final Duration idleLimit;

    public AuthController(AuthService authService, LoginAttemptLimiter loginAttemptLimiter, Clock clock,
            @Value("${server.servlet.session.timeout:30m}") Duration idleLimit, PersistentLoginService devices) {
        this.authService = authService;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.clock = clock;
        this.devices = devices;
        this.idleLimit = idleLimit;
    }

    @GetMapping("/alive")
    public AliveResponse alive() {
        return new AliveResponse(idleLimit.toSeconds());
    }

    public record AliveResponse(long idleSeconds) {
    }

    @PostMapping("/signup")
    public ResponseEntity<?> signup(@RequestBody SignupRequest request) {
        String error = SignupValidator.validate(request);
        if (error != null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(error));
        }

        if (authService.emailExists(request.email())) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(new MessageResponse("이미 가입된 이메일입니다."));
        }

        User user;
        try {
            user = authService.createUser(request.email(), request.password(), request.nickname());
        } catch (DataIntegrityViolationException e) {
            if (authService.emailExists(request.email())) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(new MessageResponse("이미 가입된 이메일입니다."));
            }
            throw e;
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(UserResponse.from(user));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request, HttpServletRequest httpRequest,
            HttpServletResponse response) {
        if (request == null || request.email() == null || request.email().isBlank()
                || request.password() == null || request.password().isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse("이메일과 비밀번호를 입력해 주세요."));
        }

        String email = AuthService.normalizeEmail(request.email());
        String ip = httpRequest.getRemoteAddr();
        Duration wait = loginAttemptLimiter.checkAndCount(email, ip);
        if (wait != null) {
            return TooManyAttempts.answer(wait, "로그인 시도가 너무 많습니다.");
        }

        User user = authService.login(request.email(), request.password());
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new MessageResponse("이메일 또는 비밀번호가 올바르지 않습니다."));
        }

        loginAttemptLimiter.loginSucceeded(email, ip);
        SessionIssuer.start(user, Boolean.TRUE.equals(request.rememberMe()), httpRequest, response, devices, clock);
        return ResponseEntity.ok(UserResponse.from(user));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        User user = null;
        if (userId != null) {
            user = authService.findUser(userId);
        }

        if (user == null) {
            LoginSession.end(httpRequest.getSession(false));
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new MessageResponse("로그인이 필요합니다."));
        }

        return ResponseEntity.ok(UserResponse.from(user));
    }

    @GetMapping("/local-key")
    public ResponseEntity<?> localKey(HttpServletRequest request) {
        LoginSession.Principal principal = LoginSession.principal(request);
        String key = principal == null ? null : authService.localKey(principal.userId(), principal.version());
        if (key == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new MessageResponse("로그인이 필요합니다."));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new LocalKeyResponse(principal.userId(), key));
    }

    public record LocalKeyResponse(Long userId, String key) {
        @Override
        public String toString() {
            return "LocalKeyResponse[userId=" + userId + "]";
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest httpRequest, HttpServletResponse response) {
        String hash = LoginSession.principal(httpRequest).deviceHash();
        if (hash != null) {
            devices.revoke(hash);
            devices.writeCookie(httpRequest, response, null);
        }
        LoginSession.end(httpRequest.getSession(false));
        return ResponseEntity.noContent().build();
    }
}
