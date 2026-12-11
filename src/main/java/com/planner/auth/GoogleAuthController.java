package com.planner.auth;

import java.time.Clock;
import java.time.Duration;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.planner.auth.GoogleNonceStore.Challenge;
import com.planner.auth.GoogleNonceStore.Purpose;
import com.planner.common.AttemptLimiter;
import com.planner.common.TooManyAttempts;
import com.planner.config.AccountMatchInterceptor;
import com.planner.user.User;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/auth/google")
public class GoogleAuthController {
    private final GoogleLoginConfig config;
    private final GoogleCredentialVerifier verifier;
    private final GoogleNonceStore nonces;
    private final GoogleAccountService accounts;
    private final GoogleLinkGuard linkGuard;
    private final PersistentLoginService devices;
    private final Clock clock;
    private final AttemptLimiter issueLimit;
    private final AttemptLimiter submitLimit;

    public GoogleAuthController(GoogleLoginConfig config, GoogleCredentialVerifier verifier, GoogleNonceStore nonces,
            GoogleAccountService accounts, GoogleLinkGuard linkGuard, PersistentLoginService devices, Clock clock) {
        this.config = config;
        this.verifier = verifier;
        this.nonces = nonces;
        this.accounts = accounts;
        this.linkGuard = linkGuard;
        this.devices = devices;
        this.clock = clock;
        this.issueLimit = new AttemptLimiter(clock, 60, Duration.ofMinutes(1));
        this.submitLimit = new AttemptLimiter(clock, 30, Duration.ofMinutes(1));
    }

    record Config(boolean enabled, String clientId) {}
    record LinkStatus(boolean linked) {}
    record NonceRequest(String purpose) {}
    record NonceResponse(String nonce) {}
    record Submission(String credential, Boolean rememberMe) {
        @Override public String toString() { return "Google submission [redacted]"; }
    }

    @GetMapping("/config")
    public Config config() { return new Config(config.enabled(), config.clientId()); }

    @GetMapping("/status")
    public LinkStatus status(HttpServletRequest req) {
        Long owner = LoginSession.getUserId(req);
        if (owner == null) throw GoogleCredentialVerifier.invalid();
        return new LinkStatus(accounts.isLinked(owner));
    }

    @PostMapping("/nonce")
    public ResponseEntity<?> nonce(@RequestBody NonceRequest body, HttpServletRequest req, HttpServletResponse res) throws Exception {
        requireEnabled();
        Duration wait = issueLimit.checkAndCount(req.getRemoteAddr()); // limit before allocating an anonymous session
        if (wait != null) return limited(wait);
        if (body != null && "login".equals(body.purpose())) {
            if (!anonymous(req)) return accountChanged();
            return ResponseEntity.ok(new NonceResponse(nonces.issue(req.getSession(), Purpose.LOGIN, null)));
        }
        if (body == null || !"link".equals(body.purpose()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Google 인증 용도가 올바르지 않습니다.");
        if (!linkGuard.authorize(req, res)) return null; // the same protected interceptors have written the API error
        Long owner = LoginSession.getUserId(req);
        HttpSession session = req.getSession(false);
        if (session == null || owner == null) throw GoogleCredentialVerifier.invalid();
        return ResponseEntity.ok(new NonceResponse(nonces.issue(session, Purpose.LINK, owner)));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Submission body, HttpServletRequest req, HttpServletResponse res) {
        requireEnabled();
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        if (!anonymous(req)) return accountChanged();
        HttpSession session = req.getSession(false);
        VerifiedGoogleIdentity identity = verify(body, session, Purpose.LOGIN, null);
        synchronized (session) {
            ensureSession(session, null);
            if (!anonymous(req)) return accountChanged();
            User user = accounts.login(identity.subject(), identity.verifiedEmail());
            SessionIssuer.start(user, Boolean.TRUE.equals(body.rememberMe()), req, res, devices, clock);
            return ResponseEntity.ok(UserResponse.from(user));
        }
    }

    @PostMapping("/link")
    public ResponseEntity<?> link(@RequestBody Submission body, HttpServletRequest req) {
        requireEnabled();
        Long owner = LoginSession.getUserId(req); // protected by the normal login, match and activity interceptors
        if (owner == null) throw GoogleCredentialVerifier.invalid();
        if (!owner.toString().equals(req.getHeader(AccountMatchInterceptor.HEADER)))
            return accountChanged();
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        HttpSession session = req.getSession(false);
        VerifiedGoogleIdentity identity = verify(body, session, Purpose.LINK, owner);
        synchronized (session) {
            ensureSession(session, owner); // a concurrent logout/account switch while Google keys were being fetched loses
            accounts.link(owner, identity.subject(), identity.verifiedEmail());
        }
        return ResponseEntity.noContent().build();
    }

    private VerifiedGoogleIdentity verify(Submission body, HttpSession session, Purpose purpose, Long owner) {
        Challenge expected = nonces.take(session, purpose, owner);
        if (body == null || body.credential() == null || body.credential().isBlank()
                || body.credential().length() > GoogleCredentialVerifier.MAX_LENGTH) throw GoogleCredentialVerifier.invalid();
        VerifiedGoogleIdentity identity = verifier.verify(body.credential());
        nonces.match(expected, identity.nonce());
        return identity;
    }

    private static void ensureSession(HttpSession session, Long owner) {
        try {
            Object current = session.getAttribute(LoginSession.USER_ID); // also fails on invalidated sessions
            if (owner != null && !owner.equals(current)) throw GoogleCredentialVerifier.invalid();
        } catch (IllegalStateException expired) { throw GoogleCredentialVerifier.invalid(); }
    }

    private boolean anonymous(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session != null) {
            synchronized (session) {
                try { if (session.getAttribute(LoginSession.USER_ID) != null) return false; }
                catch (IllegalStateException expired) { return false; }
            }
        }
        String presented = PersistentLoginService.presented(req);
        return presented == null || devices.valid(PersistentLoginService.hash(presented)) == null;
    }

    private static ResponseEntity<CodeMessageResponse> accountChanged() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new CodeMessageResponse(
                "다른 탭에서 계정이 바뀌었습니다. 화면을 다시 불러옵니다.", "ACCOUNT_CHANGED"));
    }

    private void requireEnabled() {
        if (!config.enabled()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google 로그인이 설정되지 않았습니다.");
    }

    private ResponseEntity<MessageResponse> limited(Duration wait) {
        return TooManyAttempts.answer(wait, "Google 인증 시도가 너무 많습니다.");
    }

    @ExceptionHandler(GoogleAccountService.AccountException.class)
    ResponseEntity<CodeMessageResponse> conflict(GoogleAccountService.AccountException ex) {
        return ResponseEntity.status(ex.getStatus()).body(new CodeMessageResponse(ex.getMessage(), ex.getCode()));
    }

    // Do not let a binding/parse exception containing untrusted input reach the default error logger.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<MessageResponse> malformedBody() {
        return ResponseEntity.badRequest().body(new MessageResponse("Google 인증 요청 형식이 올바르지 않습니다."));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<MessageResponse> error(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode()).body(new MessageResponse(ex.getReason()));
    }
}
