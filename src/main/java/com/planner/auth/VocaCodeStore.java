package com.planner.auth;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import com.planner.user.User;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionBindingEvent;
import jakarta.servlet.http.HttpSessionBindingListener;

@Component
final class VocaCodeStore {
    static final int CAPACITY = 2048;
    private static final String BINDING = VocaCodeStore.class.getName();
    private static final Base64.Encoder URL = Base64.getUrlEncoder().withoutPadding();
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final Pattern VERIFIER = Pattern.compile("[A-Za-z0-9._~-]{43,128}");
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Grant> grants = new HashMap<>();
    private final AuthService auth;
    private final PersistentLoginService devices;
    private final Clock clock;

    VocaCodeStore(AuthService auth, PersistentLoginService devices, Clock clock) {
        this.auth = auth;
        this.devices = devices;
        this.clock = clock;
    }

    record Identity(String subject, String nickname) {}
    private record Grant(Long userId, int version, String deviceHash, Binding binding, String subject,
            byte[] challenge, Instant deadline) {
        boolean expired(Instant now) { return binding.ended || !now.isBefore(deadline); }
    }

    private static final class Binding implements HttpSessionBindingListener {
        private volatile boolean ended;
        @Override public void valueUnbound(HttpSessionBindingEvent event) { ended = true; }
    }

    String issue(LoginSession.Principal owner, HttpSession session, String challenge) {
        if (!TOKEN.matcher(challenge).matches()) throw invalid();
        byte[] digest = Base64.getUrlDecoder().decode(challenge);
        if (!URL.encodeToString(digest).equals(challenge)) throw invalid();
        if (owner == null || session == null) throw signedOut();
        Binding binding = bind(session, owner);
        String key = auth.localKey(owner.userId(), owner.version());
        if (key == null || binding.ended) throw signedOut();
        String subject = subject(key);
        synchronized (grants) {
            Instant now = clock.instant();
            grants.values().removeIf(grant -> grant.expired(now));
            if (grants.size() >= CAPACITY) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "잠시 후 다시 시도해 주세요.");
            }
            byte[] bytes = new byte[32];
            random.nextBytes(bytes);
            String code = URL.encodeToString(bytes);
            grants.put(code, new Grant(owner.userId(), owner.version(), owner.deviceHash(), binding, subject,
                    digest, now.plusSeconds(60)));
            return code;
        }
    }

    private static Binding bind(HttpSession session, LoginSession.Principal owner) {
        synchronized (session) {
            try {
                if (!owner.userId().equals(session.getAttribute(LoginSession.USER_ID))
                        || owner.version() != LoginSession.getSessionVersion(session)) throw signedOut();
                if (session.getAttribute(BINDING) instanceof Binding active) return active;
                Binding binding = new Binding();
                session.setAttribute(BINDING, binding);
                return binding;
            } catch (IllegalStateException expired) {
                throw signedOut();
            }
        }
    }

    Identity redeem(String code, String verifier) {
        if (!TOKEN.matcher(code).matches()) throw invalid();
        Grant grant;
        synchronized (grants) { grant = grants.remove(code); }
        if (grant == null || grant.expired(clock.instant()) || !VERIFIER.matcher(verifier).matches()
                || !MessageDigest.isEqual(grant.challenge(), sha256(verifier))) throw invalid();
        if (grant.deviceHash() != null && devices.valid(grant.deviceHash()) == null) throw invalid();
        User user = auth.findUser(grant.userId());
        if (user == null || user.getSessionVersion() != grant.version()
                || !grant.subject().equals(subject(user.ensureLocalKey())) || grant.expired(clock.instant())) throw invalid();
        return new Identity(grant.subject(), user.getNickname());
    }

    private static byte[] sha256(String verifier) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String subject(String key) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(Base64.getDecoder().decode(key), "HmacSHA256"));
            return URL.encodeToString(mac.doFinal("smart-planner:voca:subject:v1".getBytes(StandardCharsets.US_ASCII)));
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "연동 요청이 유효하지 않습니다.");
    }

    private static ResponseStatusException signedOut() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "다시 로그인해 주세요.");
    }
}
