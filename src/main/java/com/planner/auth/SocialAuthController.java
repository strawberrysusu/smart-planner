package com.planner.auth;

import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.common.AttemptLimiter;
import com.planner.common.RuleException;
import com.planner.user.User;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/auth/social")
public class SocialAuthController {
    private static final String HOST = "pentask.duckdns.org";
    private static final String FLOW = SocialAuthController.class.getName();
    private static final long TTL = Duration.ofMinutes(10).toMillis();
    private final SecureRandom random = new SecureRandom();
    private final SocialProviderClient client;
    private final SocialAccountService accounts;
    private final SocialEnrollmentService enrollment;
    private final PersistentLoginService devices;
    private final Clock clock;
    private final AttemptLimiter starts;
    private final AttemptLimiter submissions;
    private final boolean naverPublic;

    public SocialAuthController(SocialProviderClient client, SocialAccountService accounts,
            SocialEnrollmentService enrollment, PersistentLoginService devices, Clock clock,
            @Value("${NAVER_LOGIN_PUBLIC:false}") boolean naverPublic) {
        this.client = client;
        this.accounts = accounts;
        this.enrollment = enrollment;
        this.devices = devices;
        this.clock = clock;
        this.naverPublic = naverPublic;
        starts = new AttemptLimiter(clock, 60, Duration.ofMinutes(1));
        submissions = new AttemptLimiter(clock, 120, Duration.ofMinutes(1));
    }

    record Config(boolean naver, boolean kakao, boolean naverReviewOnly) {}
    record Start(String provider, boolean rememberMe) {}
    record Authorization(String url) {
        @Override public String toString() { return "Authorization [redacted]"; }
    }
    record Callback(String provider, String code, String state) {
        @Override public String toString() { return "Callback [redacted]"; }
    }
    record Enrollment(String code, String provider, String ticket, String message) {
        @Override public String toString() { return "Enrollment [redacted]"; }
    }
    record Verification(String ticket, String email, String code) {
        @Override public String toString() { return "Verification [redacted]"; }
    }
    private record Challenge(String provider, String state, String verifier, boolean remember,
            long issued) implements Serializable {
        @Override public String toString() { return "Challenge [redacted]"; }
    }
    private record Pending(String provider, String subject, String ticket, boolean remember,
            long expires) implements Serializable {
        @Override public String toString() { return "Pending [redacted]"; }
    }

    @GetMapping("/config")
    Config config(HttpServletRequest req) {
        boolean enabled = official(req) && enrollment.enabled();
        return new Config(enabled && client.enabled("naver"), enabled && client.enabled("kakao"), !naverPublic);
    }

    @PostMapping("/start")
    ResponseEntity<?> start(@RequestBody Start body, HttpServletRequest req) {
        check(req, starts);
        requireEnabled(body.provider());
        if (!RecoveryTicket.canRecover(req, devices)) return RecoveryTicket.accountChanged();
        HttpSession session = req.getSession();
        synchronized (session) {
            if (!RecoveryTicket.canRecover(req, devices)) return RecoveryTicket.accountChanged();
            var challenge = new Challenge(body.provider(), token(), token(), body.rememberMe(), clock.millis());
            String url = client.authorize(body.provider(), redirect(body.provider()), challenge.state(), challenge.verifier());
            session.setAttribute(FLOW, challenge);
            return ResponseEntity.ok(new Authorization(url));
        }
    }

    @PostMapping("/callback")
    ResponseEntity<?> callback(@RequestBody Callback body, HttpServletRequest req, HttpServletResponse res) {
        check(req, submissions);
        requireEnabled(body.provider());
        if (!RecoveryTicket.canRecover(req, devices)) return RecoveryTicket.accountChanged();
        HttpSession session = requireSession(req);
        Challenge login;
        String inFlight = token();
        synchronized (session) {
            if (!(flow(session) instanceof Challenge challenge)
                    || !challenge.provider().equals(body.provider()) || !same(challenge.state(), body.state())
                    || clock.millis() >= challenge.issued() + TTL) throw invalid();
            login = challenge;
            // 교환 중 재전송을 막고 다른 탭이 새로 시작한 인증을 덮어쓰지 않는다.
            session.setAttribute(FLOW, inFlight);
        }
        String subject = client.exchange(login.provider(), redirect(login.provider()), login.state(),
                login.verifier(), body.code());
        synchronized (session) {
            if (!RecoveryTicket.canRecover(req, devices)) return RecoveryTicket.accountChanged();
            if (!inFlight.equals(flow(session)) || clock.millis() >= login.issued() + TTL) throw invalid();
            session.removeAttribute(FLOW);
            User owner = accounts.findOwner(login.provider(), subject);
            if (owner == null) {
                var pending = new Pending(login.provider(), subject, token(), login.remember(), clock.millis() + TTL);
                session.setAttribute(FLOW, pending);
                return ResponseEntity.status(HttpStatus.CONFLICT).body(new Enrollment(
                        "SOCIAL_ENROLL", login.provider(), pending.ticket(), "처음 연결할 이메일을 확인해 주세요."));
            }
            if (owner.isDeletionPending()) {
                if (login.issued() < owner.getDeletionRequestedAt().atZone(clock.getZone()).toInstant().toEpochMilli())
                    throw invalid();
                return RecoveryTicket.offer(owner, login.remember(), req, devices, clock);
            }
            return signIn(owner, login.remember(), req, res);
        }
    }

    @PostMapping("/send")
    ResponseEntity<?> send(@RequestBody Verification body, HttpServletRequest req) {
        check(req, submissions);
        if (!RecoveryTicket.canRecover(req, devices)) return RecoveryTicket.accountChanged();
        HttpSession session = requireSession(req);
        Pending pending;
        synchronized (session) {
            pending = pending(session, body.ticket());
        }
        enrollment.send(pending.provider(), pending.subject(), body.email(), req.getRemoteAddr(), pending.ticket());
        synchronized (session) {
            if (!RecoveryTicket.canRecover(req, devices)) return RecoveryTicket.accountChanged();
            if (!pending.equals(flow(session))) throw invalid();
            session.setAttribute(FLOW, new Pending(pending.provider(), pending.subject(), pending.ticket(),
                    pending.remember(), clock.millis() + TTL));
        }
        return ResponseEntity.ok(new MessageResponse("인증번호를 보냈어요. 10분 안에 입력해 주세요."));
    }

    @PostMapping("/confirm")
    ResponseEntity<?> confirm(@RequestBody Verification body, HttpServletRequest req, HttpServletResponse res) {
        check(req, submissions);
        if (!RecoveryTicket.canRecover(req, devices)) return RecoveryTicket.accountChanged();
        HttpSession session = requireSession(req);
        synchronized (session) {
            if (!RecoveryTicket.canRecover(req, devices)) return RecoveryTicket.accountChanged();
            var pending = pending(session, body.ticket());
            User owner = enrollment.confirm(pending.provider(), pending.subject(), body.email(), body.code(), pending.ticket());
            session.removeAttribute(FLOW);
            return signIn(owner, pending.remember(), req, res);
        }
    }

    private ResponseEntity<?> signIn(User owner, boolean remember, HttpServletRequest req, HttpServletResponse res) {
        SessionIssuer.start(owner, remember, req, res, devices, clock);
        return ResponseEntity.ok(UserResponse.from(owner));
    }

    private Pending pending(HttpSession session, String ticket) {
        if (!(flow(session) instanceof Pending current) || !same(current.ticket(), ticket)
                || clock.millis() >= current.expires()) throw invalid();
        requireEnabled(current.provider());
        return current;
    }

    private static HttpSession requireSession(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) throw invalid();
        return session;
    }

    private static Object flow(HttpSession session) {
        try { return session.getAttribute(FLOW); }
        catch (IllegalStateException expired) { throw invalid(); }
    }

    private static boolean official(HttpServletRequest req) {
        return req.isSecure() && HOST.equalsIgnoreCase(req.getServerName());
    }

    private static String redirect(String provider) { return "https://" + HOST + "/oauth/" + provider; }

    private void check(HttpServletRequest req, AttemptLimiter limiter) {
        if (!official(req) || !enrollment.enabled()) throw disabled();
        if (limiter.checkAndCount(req.getRemoteAddr()) != null)
            throw new RuleException(HttpStatus.TOO_MANY_REQUESTS, "요청이 너무 많아요. 잠시 후 다시 시도해 주세요.");
    }

    private void requireEnabled(String provider) {
        if (!("naver".equals(provider) || "kakao".equals(provider)) || !client.enabled(provider)) throw disabled();
    }

    private static boolean same(String expected, String presented) {
        return presented != null && presented.length() == expected.length() && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.US_ASCII), presented.getBytes(StandardCharsets.UTF_8));
    }

    private String token() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static RuleException invalid() {
        return new RuleException(HttpStatus.BAD_REQUEST, "로그인 요청이 만료됐거나 일치하지 않아요. 처음부터 다시 시도해 주세요.");
    }

    private static RuleException disabled() {
        return new RuleException(HttpStatus.NOT_FOUND, "현재 사용할 수 없는 로그인 방법이에요.");
    }

    @ExceptionHandler(RuleException.class)
    ResponseEntity<MessageResponse> error(RuleException error) {
        return ResponseEntity.status(error.getStatus()).body(new MessageResponse(error.getMessage()));
    }
}
