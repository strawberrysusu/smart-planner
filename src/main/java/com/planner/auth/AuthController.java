package com.planner.auth;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Autowired;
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
    private final SignupVerificationService signupVerifications;
    private final EmailDomainVerifier emailDomains;

    public AuthController(AuthService authService, LoginAttemptLimiter loginAttemptLimiter, Clock clock,
            @Value("${server.servlet.session.timeout:30m}") Duration idleLimit, PersistentLoginService devices,
            SignupVerificationService signupVerifications) {
        this(authService, loginAttemptLimiter, clock, idleLimit, devices, signupVerifications, EmailDomainVerifier.disabled());
    }

    @Autowired
    public AuthController(AuthService authService, LoginAttemptLimiter loginAttemptLimiter, Clock clock,
            @Value("${server.servlet.session.timeout:30m}") Duration idleLimit, PersistentLoginService devices,
            SignupVerificationService signupVerifications, EmailDomainVerifier emailDomains) {
        this.authService = authService;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.clock = clock;
        this.devices = devices;
        this.idleLimit = idleLimit;
        this.signupVerifications = signupVerifications;
        this.emailDomains = emailDomains;
    }

    @GetMapping("/alive")
    public AliveResponse alive() {
        return new AliveResponse(idleLimit.toSeconds());
    }

    public record AliveResponse(long idleSeconds) {
    }

    private static final String SIGNUP_DISABLED = "메일 발송이 설정되지 않아 회원가입을 사용할 수 없습니다.";
    private static final String SIGNUP_REQUESTED = "인증번호를 보내드렸어요. 10분 안에 입력해 주세요.";
    private static final String INVALID_EMAIL_DOMAIN = "이메일 도메인을 확인할 수 없습니다. 주소를 다시 확인해 주세요.";
    private static final String INVALID_CODE = "인증번호가 올바르지 않거나 만료되었습니다. 5회 실패하면 다시 요청해 주세요.";
    private static final String TOO_MANY = "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.";

    @PostMapping("/signup")
    public ResponseEntity<?> signup(@RequestBody(required = false) SignupRequest request,
            HttpServletRequest httpRequest) {
        if (!signupVerifications.enabled()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new MessageResponse(SIGNUP_DISABLED));
        }
        String error = SignupValidator.validate(request);
        if (error != null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(error));
        }
        String email = AuthService.normalizeEmail(request.email());
        if (!emailDomains.accepts(email)) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(INVALID_EMAIL_DOMAIN));
        }
        if (authService.emailExists(email)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(new MessageResponse("이미 가입된 이메일입니다."));
        }
        if (!signupVerifications.request(email, request.password(), request.nickname().trim(),
                httpRequest.getRemoteAddr())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(new MessageResponse(TOO_MANY));
        }
        return ResponseEntity.ok(new MessageResponse(SIGNUP_REQUESTED));
    }

    @PostMapping("/signup/verify")
    public ResponseEntity<?> verifySignup(@RequestBody(required = false) SignupVerification body) {
        if (!signupVerifications.enabled()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new MessageResponse(SIGNUP_DISABLED));
        }
        String rawEmail = body == null ? null : body.email();
        if (rawEmail == null || rawEmail.trim().length() > 100 || !SignupValidator.looksLikeEmail(rawEmail.trim())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse("이메일 형식을 확인해 주세요."));
        }
        String email = AuthService.normalizeEmail(rawEmail);
        if (body.code() == null || !body.code().matches("[0-9]{6}")) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(INVALID_CODE));
        }
        SignupVerificationService.Pending pending = signupVerifications.verify(email, body.code());
        if (pending == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(INVALID_CODE));
        }
        User user;
        try {
            user = authService.createUserWithPasswordHash(pending.email(), pending.passwordHash(), pending.nickname());
        } catch (DataIntegrityViolationException e) {
            if (authService.emailExists(email)) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(new MessageResponse("이미 가입된 이메일입니다."));
            }
            throw e;
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(UserResponse.from(user));
    }

    record SignupVerification(String email, String code) {
        @Override public String toString() { return "SignupVerification"; }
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

        User user = authService.verifyLoginPassword(request.email(), request.password());
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new MessageResponse("이메일 또는 비밀번호가 올바르지 않습니다."));
        }

        loginAttemptLimiter.loginSucceeded(email, ip);
        if (user.isDeletionPending()) {
            return RecoveryTicket.offer(user, Boolean.TRUE.equals(request.rememberMe()), httpRequest, devices, clock);
        }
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

        if (user == null || user.isDeletionPending()) {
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
