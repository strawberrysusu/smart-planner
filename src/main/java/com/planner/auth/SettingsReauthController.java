package com.planner.auth;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/reauth")
public class SettingsReauthController {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final SettingsEmailCode email;
    private final SettingsGoogleIdentity google;
    private final SettingsProof proof;
    private final Clock clock;
    private static final long WINDOW = Duration.ofMinutes(10).toMillis();
    private final ConcurrentHashMap<Long, Failure> failures = new ConcurrentHashMap<>();
    private final Object[] locks = new Object[128];

    public SettingsReauthController(UserRepository users, PasswordEncoder passwords, SettingsEmailCode email,
            SettingsGoogleIdentity google, SettingsProof proof, Clock clock) {
        this.users = users;
        this.passwords = passwords;
        this.email = email;
        this.google = google;
        this.proof = proof;
        this.clock = clock;
        java.util.Arrays.setAll(locks, i -> new Object());
    }

    private record Failure(int count, long until, int version) {}
    record Methods(boolean emailAllowed, boolean mailAvailable, String googleClientId) {}
    record Check(String password, String code, String credential, String preparedNonce) {
        @Override public String toString() { return "Check [redacted]"; }
    }

    private LoginSession.Principal actor(HttpServletRequest request) {
        var actor = LoginSession.principal(request);
        if (actor.session() != null) return actor;
        return new LoginSession.Principal(actor.userId(), actor.version(), actor.deviceHash(), request.getSession(false), false);
    }

    // 비밀번호를 새로 만들면 세션 버전이 바뀐다. 예전 비밀번호로 틀린 횟수는 이어서 세지 않는다.
    private Failure failure(LoginSession.Principal actor) {
        Failure failure = failures.get(actor.userId());
        return failure == null || failure.version() != actor.version() ? null : failure;
    }

    @GetMapping
    public Methods methods(HttpServletRequest request) {
        var links = email.links(LoginSession.getUserId(request));
        return new Methods(links.emailAllowed(), email.available(), links.google() ? google.clientId() : "");
    }

    @PostMapping("/email")
    public ResponseEntity<?> send(HttpServletRequest request) {
        var actor = actor(request);
        Failure failure = failure(actor);
        if (blocked(failure)) return limited(failure);
        String error = email.send(actor);
        if (error == null) return ResponseEntity.noContent().build();
        if (error.equals("REAUTH_SEND_LIMIT")) return error(429, error, "1분 후에 다시 요청해 주세요.");
        return error(403, "REAUTH_MAIL", "인증번호를 보낼 수 없습니다.");
    }

    @PostMapping
    public ResponseEntity<?> check(@RequestBody Check body, HttpServletRequest request) {
        var actor = actor(request);
        long id = actor.userId();
        boolean byGoogle = body.credential() != null || body.preparedNonce() != null;
        VerifiedGoogleIdentity identity = null;
        if (byGoogle && body.password() == null && body.code() == null) {
            Failure failure = failure(actor);
            if (blocked(failure)) return limited(failure);
            // Google 서명 키를 가져오는 동안 다른 회원의 인증을 잠그지 않는다.
            identity = google.verify(actor, body.credential(), body.preparedNonce());
        }
        synchronized (locks[Math.floorMod(id, locks.length)]) {
            Failure failure = failure(actor);
            if (blocked(failure)) return limited(failure);
            boolean byCode = body.code() != null;
            boolean verified = byGoogle ? google.matches(actor, identity)
                    : byCode ? body.password() == null && email.consume(actor, body.code())
                    : matches(actor, body.password());
            if (!verified) {
                long now = clock.millis();
                if (failures.size() >= 10000) failures.values().removeIf(f -> f.until() <= now);
                int count = failure != null && failure.until() > now ? failure.count() + 1 : 1;
                Failure next = new Failure(count, now + WINDOW, actor.version());
                failures.put(id, next);
                if (blocked(next)) return limited(next);
                if (byGoogle) return error(403, "REAUTH_GOOGLE", "연결된 Google 계정으로 다시 확인해 주세요.");
                return byCode ? error(403, "REAUTH_CODE", "인증번호가 맞지 않거나 만료되었습니다.")
                        : error(403, "REAUTH_PASSWORD", "현재 비밀번호가 맞지 않습니다.");
            }
            failures.remove(id);
            email.clear(actor);
            var grant = proof.issue(actor, !byGoogle && !byCode);
            return grant == null ? error(403, "REAUTH_REQUIRED", "다시 본인 확인을 해 주세요.") : ResponseEntity.ok(grant);
        }
    }

    private boolean matches(LoginSession.Principal actor, String password) {
        if (password == null || password.isEmpty() || password.getBytes(StandardCharsets.UTF_8).length > 72) return false;
        var user = users.findById(actor.userId()).orElse(null);
        return user != null && actor.version() == user.getSessionVersion() && passwords.matches(password, user.getPasswordHash());
    }

    private boolean blocked(Failure failure) {
        return failure != null && failure.count() >= 5 && failure.until() > clock.millis();
    }

    private ResponseEntity<?> limited(Failure failure) {
        long seconds = Math.max(1, (failure.until() - clock.millis() + 999) / 1000);
        return ResponseEntity.status(429).header("Retry-After", Long.toString(seconds))
                .body(new CodeMessageResponse("본인 확인을 5회 실패했습니다. 잠시 후 다시 시도해 주세요.", "REAUTH_LIMIT"));
    }

    private ResponseEntity<?> error(int status, String code, String message) {
        return ResponseEntity.status(status).body(new CodeMessageResponse(message, code));
    }
}
