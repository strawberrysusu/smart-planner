package com.planner.auth;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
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
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletResponse;

// 가입, 로그인, 내 정보, 로그아웃 요청을 받는 곳. 주소는 전부 /api/auth 로 시작한다
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final Clock clock;
    private final PersistentLoginService devices;
    // 사람이 아무것도 하지 않아도 로그인이 남아 있는 시간 (server.servlet.session.timeout, 30분)
    private final Duration idleLimit;

    public AuthController(AuthService authService, LoginAttemptLimiter loginAttemptLimiter, Clock clock,
            @Value("${server.servlet.session.timeout:30m}") Duration idleLimit, PersistentLoginService devices) {
        this.authService = authService;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.clock = clock;
        this.devices = devices;
        this.idleLimit = idleLimit;
    }

    // "아직 쓰고 있어요" 알리기. 화면은 사람이 글을 쓰는 동안 몇 분에 한 번 이 주소를 부른다 (frontend/src/api.ts 의 noteTyping).
    // 면접 답처럼 긴 글은 쓰는 동안 서버에 요청이 하나도 가지 않아서, 30분 로그아웃이 쓰는 도중에 와 버렸다 (Codex 3차 1번).
    // 하는 일은 없다. 문지기 2가 다른 요청과 똑같이 로그인과 30분을 검사하고, 사람이 한 요청이라 "마지막으로 한 시각"을 지금으로 바꾼다.
    // 답에는 그 30분을 초로 넣어 준다. 화면은 이 값의 3분의 1(최대 5분)마다 한 번만 부른다
    @GetMapping("/alive")
    public AliveResponse alive() {
        return new AliveResponse(idleLimit.toSeconds());
    }

    // alive 의 답: 사람이 아무것도 하지 않아도 되는 시간(초)
    public record AliveResponse(long idleSeconds) {
    }

    // 회원가입
    @PostMapping("/signup")
    public ResponseEntity<?> signup(@RequestBody SignupRequest request) {
        // 1. 입력값 검사. 문제가 있으면 400 과 안내 문장을 돌려준다
        String error = SignupValidator.validate(request);
        if (error != null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(error));
        }

        // 2. 이미 가입된 이메일이면 409
        if (authService.emailExists(request.email())) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(new MessageResponse("이미 가입된 이메일입니다."));
        }

        // 3. 저장. 두 사람이 같은 이메일로 동시에 가입하면 DB의 "중복 금지" 약속에 걸리므로 그때도 409.
        //    DB 약속에 걸린 까닭이 이메일이 아닐 수도 있으므로(예: 열 길이), 그 이메일이 정말 있는지 다시 보고 있을 때만 409 로 답한다.
        //    아니면 예외를 그대로 던진다. 그러면 500 이 되고 서버 로그에 진짜 원인이 남는다
        User user;
        try {
            user = authService.createUser(request.email(), request.password(), request.nickname());
        } catch (DataIntegrityViolationException e) {
            if (authService.emailExists(request.email())) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(new MessageResponse("이미 가입된 이메일입니다."));
            }
            throw e;
        }

        // 4. 성공하면 201 과 회원 정보(비밀번호 없음)
        return ResponseEntity.status(HttpStatus.CREATED).body(UserResponse.from(user));
    }

    // 로그인
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request, HttpServletRequest httpRequest,
            HttpServletResponse response) {
        if (request == null || request.email() == null || request.email().isBlank()
                || request.password() == null || request.password().isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse("이메일과 비밀번호를 입력해 주세요."));
        }

        // 같은 이메일이나 같은 곳(IP)에서 짧은 시간에 너무 여러 번 시도했으면, 비밀번호를 비교하지 않고 429 로 돌려보낸다.
        // IP 는 운영 서버에서 nginx 가 알려 준 실제 접속 주소다 (application-prod.properties 참고)
        String email = AuthService.normalizeEmail(request.email());
        String ip = httpRequest.getRemoteAddr();
        Duration wait = loginAttemptLimiter.checkAndCount(email, ip);
        if (wait != null) {
            return TooManyAttempts.answer(wait, "로그인 시도가 너무 많습니다.");
        }

        // 없는 이메일이든 틀린 비밀번호든 똑같은 문장으로 답한다. 어느 쪽이 틀렸는지 알려 주지 않는다
        User user = authService.login(request.email(), request.password());
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new MessageResponse("이메일 또는 비밀번호가 올바르지 않습니다."));
        }

        loginAttemptLimiter.loginSucceeded(email, ip);
        HttpSession previous = httpRequest.getSession(false);
        String previousHash = null;
        if (previous != null) {
            synchronized (previous) {
                try { previousHash = (String) previous.getAttribute(LoginSession.DEVICE_HASH); }
                catch (IllegalStateException expired) { /* the presented cookie is still revoked below */ }
            }
        }
        String presented = PersistentLoginService.presented(httpRequest);
        String token = devices.replace(user, Boolean.TRUE.equals(request.rememberMe()), previousHash,
                PersistentLoginService.hash(presented));
        LoginSession.start(httpRequest, user.getId(), user.getSessionVersion(), PersistentLoginService.hash(token), clock.millis());
        if (token != null || presented != null || previousHash != null) devices.writeCookie(httpRequest, response, token);
        return ResponseEntity.ok(UserResponse.from(user));
    }

    // 지금 로그인한 사람이 누구인지
    @GetMapping("/me")
    public ResponseEntity<?> me(HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        User user = null;
        if (userId != null) {
            user = authService.findUser(userId);
        }

        // 로그인하지 않았거나, 세션에 적힌 회원이 DB에서 사라졌으면 401
        if (user == null) {
            LoginSession.end(httpRequest.getSession(false));
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new MessageResponse("로그인이 필요합니다."));
        }

        return ResponseEntity.ok(UserResponse.from(user));
    }

    // 로그아웃
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest httpRequest, HttpServletResponse response) {
        // Revoke the credential that actually authenticated this request, after CSRF and account matching.
        String hash = LoginSession.principal(httpRequest).deviceHash();
        if (hash != null) {
            devices.revoke(hash);
            devices.writeCookie(httpRequest, response, null);
        }
        LoginSession.end(httpRequest.getSession(false));
        return ResponseEntity.noContent().build();
    }
}
