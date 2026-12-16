package com.planner.auth;

import java.time.Clock;
import java.time.Duration;

import org.springframework.http.CacheControl;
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
    private final GooglePairService pairs;
    private final GoogleLinkGuard linkGuard;
    private final PersistentLoginService devices;
    private final Clock clock;
    private final AttemptLimiter issueLimit;
    private final AttemptLimiter submitLimit;
    private final LoginAttemptLimiter loginAttempts;

    public GoogleAuthController(GoogleLoginConfig config, GoogleCredentialVerifier verifier, GoogleNonceStore nonces,
            GoogleAccountService accounts, GoogleLinkGuard linkGuard, PersistentLoginService devices, Clock clock,
            LoginAttemptLimiter loginAttempts, GooglePairService pairs) {
        this.pairs = pairs;
        this.config = config;
        this.verifier = verifier;
        this.nonces = nonces;
        this.accounts = accounts;
        this.linkGuard = linkGuard;
        this.devices = devices;
        this.loginAttempts = loginAttempts;
        this.clock = clock;
        this.issueLimit = new AttemptLimiter(clock, 60, Duration.ofMinutes(1));
        this.submitLimit = new AttemptLimiter(clock, 30, Duration.ofMinutes(1));
    }

    record PairRequest(String credential, String email, String password, Boolean rememberMe) {
        @Override public String toString() { return "Google pair [redacted]"; }
    }
    record UnpairRequest(Long pairId) {}
    record ChoiceRequest(String choiceTicket, String account, Boolean rememberMe) {
        @Override public String toString() { return "Google choice [redacted]"; }
    }
    record ChoicePrompt(String code, String message, String choiceTicket, String email, String alternateEmail) {
        @Override public String toString() { return "Google choice prompt [redacted]"; }
    }
    record ConnectRequest(String signupTicket, String email, String password, Boolean rememberMe) {
        @Override public String toString() { return "Google connect [redacted]"; }
    }
    record SignupConfirmation(String signupTicket, Boolean rememberMe) {
        @Override public String toString() { return "Google signup [redacted]"; }
    }
    record SignupPrompt(String code, String message, String signupTicket, String email) {
        @Override public String toString() { return "Google signup prompt [redacted]"; }
    }
    record Confirmation(String linkTicket, String password, Boolean rememberMe) {
        @Override public String toString() { return "Google confirmation [redacted]"; }
    }
    record LinkPrompt(String code, String message, String linkTicket, String email) {
        @Override public String toString() { return "Google link prompt [redacted]"; }
    }
    record Config(boolean enabled, String clientId) {}
    record LinkStatus(boolean linked) {}
    record NonceRequest(String purpose, Boolean prepare) {}
    record NonceResponse(String nonce) {}
    record Submission(String credential, Boolean rememberMe, String preparedNonce) {
        Submission(String credential, Boolean rememberMe) { this(credential, rememberMe, null); }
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
            return ResponseEntity.ok(new NonceResponse(Boolean.TRUE.equals(body.prepare())
                    ? nonces.prepareLogin(req.getSession()) : nonces.issue(req.getSession(), Purpose.LOGIN, null)));
        }
        boolean pair = body != null && "pair".equals(body.purpose());
        boolean reauth = body != null && "reauth".equals(body.purpose());
        if (!pair && !reauth && (body == null || !"link".equals(body.purpose())))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Google 인증 용도가 올바르지 않습니다.");
        if (!linkGuard.authorize(req, res)) return null;
        Long owner = LoginSession.getUserId(req);
        HttpSession session = req.getSession(false);
        if (session == null || owner == null) throw GoogleCredentialVerifier.invalid();
        if (reauth) {
            if (!accounts.hasOwnIdentity(owner)) return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(new CodeMessageResponse("연결된 Google 계정이 필요합니다.", "REAUTH_GOOGLE"));
            return ResponseEntity.ok(new NonceResponse(nonces.prepareReauth(session, owner)));
        }
        return ResponseEntity.ok(new NonceResponse(nonces.issue(session, pair ? Purpose.PAIR : Purpose.LINK, owner)));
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
            User user;
            try {
                user = accounts.login(identity.subject(), identity.verifiedEmail());
                var pair = pairs.choice(user.getId());
                if (pair != null) {
                    var pending = nonces.begin(session, user.getId(), pair.id(), identity);
                    return ResponseEntity.status(HttpStatus.CONFLICT).cacheControl(CacheControl.noStore())
                            .body(new ChoicePrompt("GOOGLE_ACCOUNT_CHOICE", "사용할 아이디를 선택해 주세요.",
                                    pending.ticket(), user.getEmail(), pair.alternate().getEmail()));
                }
            } catch (GoogleAccountService.LinkRequired required) {
                var link = nonces.begin(session, required.userId, identity);
                return ResponseEntity.status(HttpStatus.CONFLICT).cacheControl(CacheControl.noStore())
                        .body(new LinkPrompt(required.getCode(), required.getMessage(), link.ticket(), link.email()));
            } catch (GoogleAccountService.SignupRequired required) {
                var signup = nonces.begin(session, null, identity);
                return ResponseEntity.status(HttpStatus.CONFLICT).cacheControl(CacheControl.noStore())
                        .body(new SignupPrompt(required.getCode(), required.getMessage(), signup.ticket(), signup.email()));
            }
            SessionIssuer.start(user, Boolean.TRUE.equals(body.rememberMe()), req, res, devices, clock);
            return ResponseEntity.ok(UserResponse.from(user));
        }
    }

    @PostMapping("/choose")
    public ResponseEntity<?> choose(@RequestBody ChoiceRequest body, HttpServletRequest req, HttpServletResponse res) {
        requireEnabled();
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        if (!anonymous(req)) return accountChanged();
        HttpSession session = req.getSession(false);
        if (session == null || body == null) throw GooglePairService.expired();
        synchronized (session) {
            ensureSession(session, null);
            if (!anonymous(req)) return accountChanged();
            var pending = nonces.pending(session, body.choiceTicket());
            if (pending == null || pending.pairId() == null || pending.userId() == null) throw GooglePairService.expired();
            nonces.finish(session);
            User user = pairs.choose(pending, body.account());
            SessionIssuer.start(user, Boolean.TRUE.equals(body.rememberMe()), req, res, devices, clock);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UserResponse.from(user));
        }
    }

    @GetMapping("/pair")
    public ResponseEntity<?> pairStatus(HttpServletRequest req) {
        Duration wait = issueLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(pairs.status(LoginSession.getUserId(req)));
    }

    @PostMapping("/pair")
    public ResponseEntity<?> pair(@RequestBody PairRequest body, HttpServletRequest req, HttpServletResponse res) {
        requireEnabled();
        String ip = req.getRemoteAddr();
        Duration wait = submitLimit.checkAndCount(ip);
        if (wait != null) return limited(wait);
        var actor = LoginSession.principal(req);
        HttpSession session = req.getSession(false);
        var identity = verify(new Submission(body.credential(), body.rememberMe()), session, Purpose.PAIR, actor.userId());
        String email = AuthService.normalizeEmail(body.email() == null ? "" : body.email());
        synchronized (session) {
            ensureSession(session, actor.userId());
            wait = loginAttempts.checkAndCount(email, ip);
            if (wait != null) return TooManyAttempts.answer(wait, "로그인 시도가 너무 많습니다.");
            User user = pairs.pair(actor, identity.subject(), email, body.password());
            loginAttempts.loginSucceeded(email, ip);
            SessionIssuer.start(user, Boolean.TRUE.equals(body.rememberMe()), req, res, devices, clock);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UserResponse.from(user));
        }
    }

    @PostMapping("/unpair")
    public ResponseEntity<?> unpair(@RequestBody UnpairRequest body, HttpServletRequest req, HttpServletResponse res) {
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        var actor = LoginSession.principal(req);
        HttpSession session = req.getSession(false);
        if (session == null) throw GoogleCredentialVerifier.invalid();
        synchronized (session) {
            ensureSession(session, actor.userId());
            if (pairs.unpair(actor, body.pairId())) {
                LoginSession.end(session);
                devices.writeCookie(req, res, null);
            }
            return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
        }
    }

    @PostMapping("/connect")
    public ResponseEntity<?> connect(@RequestBody ConnectRequest body, HttpServletRequest req, HttpServletResponse res) {
        requireEnabled();
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        if (!anonymous(req)) return accountChanged();
        HttpSession session = req.getSession(false);
        if (session == null || body == null) return linkExpired();
        synchronized (session) {
            ensureSession(session, null);
            if (!anonymous(req)) return accountChanged();
            var pending = nonces.pending(session, body.signupTicket());
            if (pending == null || pending.userId() != null || pending.pairId() != null) return linkExpired();
            String email = AuthService.normalizeEmail(body.email() == null ? "" : body.email());
            return connectVerified(pending, email, body.password(), Boolean.TRUE.equals(body.rememberMe()), null, req, res);
        }
    }

    @PostMapping("/link/confirm")
    public ResponseEntity<?> confirmSettingsLink(@RequestBody Confirmation body, HttpServletRequest req, HttpServletResponse res) {
        requireEnabled();
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        HttpSession session = req.getSession(false);
        if (session == null || body == null) return linkExpired();
        var actor = LoginSession.principal(req);
        synchronized (session) {
            ensureSession(session, actor.userId());
            var pending = nonces.pending(session, body.linkTicket(), Purpose.LINK);
            if (pending == null || !actor.userId().equals(pending.userId())) return linkExpired();
            return connectVerified(pending, accounts.accountEmail(actor.userId()), body.password(), false, actor, req, res);
        }
    }

    private ResponseEntity<?> connectVerified(GoogleNonceStore.PendingLogin pending, String email, String password,
            boolean remember, LoginSession.Principal actor, HttpServletRequest req, HttpServletResponse res) {
        String ip = req.getRemoteAddr();
        Duration wait = loginAttempts.checkAndCount(email, ip);
        if (wait != null) return TooManyAttempts.answer(wait, "로그인 시도가 너무 많습니다.");
        User user = accounts.connect(pending, email, password, actor);
        nonces.finish(req.getSession(false));
        loginAttempts.loginSucceeded(email, ip);
        if (actor != null) return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
        SessionIssuer.start(user, remember, req, res, devices, clock);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UserResponse.from(user));
    }

    @PostMapping("/signup")
    public ResponseEntity<?> signup(@RequestBody SignupConfirmation body, HttpServletRequest req, HttpServletResponse res) {
        requireEnabled();
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        if (!anonymous(req)) return accountChanged();
        HttpSession session = req.getSession(false);
        if (session == null || body == null) return signupExpired();
        synchronized (session) {
            if (!anonymous(req)) return accountChanged();
            var signup = nonces.pending(session, body.signupTicket());
            if (signup == null || signup.userId() != null || signup.pairId() != null) return signupExpired();
            nonces.finish(session);
            User user = accounts.signup(signup.subject(), signup.email());
            SessionIssuer.start(user, Boolean.TRUE.equals(body.rememberMe()), req, res, devices, clock);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UserResponse.from(user));
        }
    }

    private static ResponseEntity<CodeMessageResponse> signupExpired() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new CodeMessageResponse(
                "가입 확인이 만료되었습니다. Google 로그인을 다시 시작해 주세요.", "GOOGLE_SIGNUP_EXPIRED"));
    }

    @PostMapping("/confirm")
    public ResponseEntity<?> confirm(@RequestBody Confirmation body, HttpServletRequest req, HttpServletResponse res) {
        requireEnabled();
        String ip = req.getRemoteAddr();
        Duration wait = submitLimit.checkAndCount(ip);
        if (wait != null) return limited(wait);
        if (!anonymous(req)) return accountChanged();
        HttpSession session = req.getSession(false);
        if (session == null || body == null) return linkExpired();
        synchronized (session) {
            if (!anonymous(req)) return accountChanged();
            var link = nonces.pending(session, body.linkTicket());
            if (link == null || link.userId() == null || link.pairId() != null) return linkExpired();
            wait = loginAttempts.checkAndCount(link.email(), ip);
            if (wait != null) return TooManyAttempts.answer(wait, "로그인 시도가 너무 많습니다.");
            User user = accounts.confirmLogin(link, body.password());
            nonces.finish(session);
            loginAttempts.loginSucceeded(link.email(), ip);
            SessionIssuer.start(user, Boolean.TRUE.equals(body.rememberMe()), req, res, devices, clock);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UserResponse.from(user));
        }
    }

    private static ResponseEntity<CodeMessageResponse> linkExpired() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new CodeMessageResponse(
                "연결 확인이 만료되었습니다. Google 로그인을 다시 시작해 주세요.", "GOOGLE_LINK_EXPIRED"));
    }

    @PostMapping("/link")
    public ResponseEntity<?> link(@RequestBody Submission body, HttpServletRequest req) {
        requireEnabled();
        Long owner = LoginSession.getUserId(req);
        if (owner == null) throw GoogleCredentialVerifier.invalid();
        if (!owner.toString().equals(req.getHeader(AccountMatchInterceptor.HEADER)))
            return accountChanged();
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        HttpSession session = req.getSession(false);
        VerifiedGoogleIdentity identity = verify(body, session, Purpose.LINK, owner);
        synchronized (session) {
            ensureSession(session, owner); // a concurrent logout/account switch while Google keys were being fetched loses
            if (!accounts.linkOrRequestPassword(owner, identity)) {
                var pending = nonces.beginLink(session, owner, identity);
                return ResponseEntity.status(HttpStatus.CONFLICT).cacheControl(CacheControl.noStore())
                        .body(new LinkPrompt("GOOGLE_DIFFERENT_EMAIL", "현재 펜타스크 비밀번호로 연결을 확인해 주세요.",
                                pending.ticket(), pending.email()));
            }
        }
        return ResponseEntity.noContent().build();
    }

    private VerifiedGoogleIdentity verify(Submission body, HttpSession session, Purpose purpose, Long owner) {
        Challenge expected = null;
        if (purpose == Purpose.LOGIN && body != null && body.preparedNonce() != null) {
            expected = nonces.takePrepared(session, body.preparedNonce());
        } else if (purpose != Purpose.PAIR) {
            expected = nonces.take(session, purpose, owner);
        }
        if (body == null || body.credential() == null || body.credential().isBlank()
                || body.credential().length() > GoogleCredentialVerifier.MAX_LENGTH) throw GoogleCredentialVerifier.invalid();
        VerifiedGoogleIdentity identity = verifier.verify(body.credential());
        if (purpose == Purpose.PAIR) nonces.consumePair(session, owner, identity.nonce());
        else nonces.match(expected, identity.nonce());
        return identity;
    }

    private static void ensureSession(HttpSession session, Long owner) {
        try {
            Object current = session.getAttribute(LoginSession.USER_ID);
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
