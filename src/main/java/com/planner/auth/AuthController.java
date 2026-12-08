package com.planner.auth;

import java.time.Duration;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.user.User;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

// 가입, 로그인, 내 정보, 로그아웃 요청을 받는 곳. 주소는 전부 /api/auth 로 시작한다
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final LoginAttemptLimiter loginAttemptLimiter;

    public AuthController(AuthService authService, LoginAttemptLimiter loginAttemptLimiter) {
        this.authService = authService;
        this.loginAttemptLimiter = loginAttemptLimiter;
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
    public ResponseEntity<?> login(@RequestBody LoginRequest request, HttpServletRequest httpRequest) {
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
            return tooManyAttempts(wait);
        }

        // 없는 이메일이든 틀린 비밀번호든 똑같은 문장으로 답한다. 어느 쪽이 틀렸는지 알려 주지 않는다
        User user = authService.login(request.email(), request.password());
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new MessageResponse("이메일 또는 비밀번호가 올바르지 않습니다."));
        }

        loginAttemptLimiter.loginSucceeded(email, ip);
        startSession(httpRequest, user.getId());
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
            endSession(httpRequest);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new MessageResponse("로그인이 필요합니다."));
        }

        return ResponseEntity.ok(UserResponse.from(user));
    }

    // 로그아웃
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest httpRequest) {
        endSession(httpRequest);
        return ResponseEntity.noContent().build();
    }

    // 429 (요청이 너무 많음). 몇 분 뒤에 다시 하면 되는지 문장으로 알려 주고,
    // 같은 내용을 초 단위로 Retry-After 머리글에도 적는다
    private ResponseEntity<MessageResponse> tooManyAttempts(Duration wait) {
        long seconds = wait.toSeconds() + (wait.toNanosPart() > 0 ? 1 : 0);
        seconds = Math.max(1, seconds);
        long minutes = (seconds + 59) / 60;
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds))
                .body(new MessageResponse("로그인 시도가 너무 많습니다. " + minutes + "분 뒤에 다시 시도해 주세요."));
    }

    // 로그인 성공 시 세션을 새로 만든다
    private void startSession(HttpServletRequest httpRequest, Long userId) {
        // 예전 세션이 있으면 버린다. 남이 미리 쥐여 준 번호표로 로그인되는 일을 막는다
        endSession(httpRequest);

        // 새 세션을 만들고, 이 세션의 주인이 몇 번 회원인지 적어 둔다.
        // 이때 브라우저에는 새 번호표(JSESSIONID 쿠키)가 나간다
        HttpSession session = httpRequest.getSession(true);
        session.setAttribute(LoginSession.USER_ID, userId);
    }

    // 세션이 있으면 없앤다. 서버가 기억하던 "이 번호표는 몇 번 회원"이 지워진다
    private void endSession(HttpServletRequest httpRequest) {
        HttpSession session = httpRequest.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

}
