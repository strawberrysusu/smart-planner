package com.planner.auth;

import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Objects;

import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpSession;

@Component
final class GoogleNonceStore {
    enum Purpose { LOGIN, LINK }
    private static final long TTL = Duration.ofMinutes(5).toMillis();
    private static final String PREFIX = GoogleNonceStore.class.getName() + ".";
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    GoogleNonceStore(Clock clock) { this.clock = clock; }

    record Challenge(String nonce, Long owner, long expiresAt) implements Serializable {}

    String issue(HttpSession session, Purpose purpose, Long owner) {
        byte[] buf = new byte[32];
        random.nextBytes(buf);
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
        synchronized (session) {
            try {
                if (purpose == Purpose.LINK && (owner == null || !owner.equals(session.getAttribute(LoginSession.USER_ID))))
                    throw GoogleCredentialVerifier.invalid();
                session.setAttribute(PREFIX + purpose, new Challenge(nonce, owner, clock.millis() + TTL));
            } catch (IllegalStateException expired) { throw GoogleCredentialVerifier.invalid(); }
        }
        return nonce;
    }

    // Remove before signature verification: even invalid submissions cannot race/reuse the same challenge.
    Challenge take(HttpSession session, Purpose purpose, Long owner) {
        if (session == null) throw GoogleCredentialVerifier.invalid();
        synchronized (session) {
            try {
                Challenge challenge = (Challenge) session.getAttribute(PREFIX + purpose);
                session.removeAttribute(PREFIX + purpose);
                if (challenge == null || !Objects.equals(owner, challenge.owner()) || challenge.expiresAt() <= clock.millis())
                    throw GoogleCredentialVerifier.invalid();
                return challenge;
            } catch (IllegalStateException expired) { throw GoogleCredentialVerifier.invalid(); }
        }
    }

    void match(Challenge expected, String supplied) {
        if (supplied == null || expected.expiresAt() <= clock.millis() || !MessageDigest.isEqual(
                expected.nonce().getBytes(StandardCharsets.US_ASCII), supplied.getBytes(StandardCharsets.UTF_8)))
            throw GoogleCredentialVerifier.invalid();
    }
}
