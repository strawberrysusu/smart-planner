package com.planner.auth;

import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Objects;
import java.util.ArrayList;

import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpSession;

@Component
final class GoogleNonceStore {
    enum Purpose { LOGIN, LINK, PAIR }
    private static final long TTL = Duration.ofMinutes(5).toMillis();
    private static final String PREFIX = GoogleNonceStore.class.getName() + ".";
    private static final String PENDING = PREFIX + "pendingLogin";
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    GoogleNonceStore(Clock clock) { this.clock = clock; }

    record Challenge(String nonce, Long owner, long expiresAt) implements Serializable {}

    private static final String PREPARED = PREFIX + "prepared";
    private static final int MAX_PREPARED = 8;

    private record Prepared(ArrayList<Challenge> entries) implements Serializable {
        @Override public String toString() { return "Prepared [redacted]"; }
    }

    String prepareLogin(HttpSession session) {
        synchronized (session) {
            try {
                if (session.getAttribute(LoginSession.USER_ID) != null) throw GoogleCredentialVerifier.invalid();
                var saved = (Prepared) session.getAttribute(PREPARED);
                var entries = saved == null ? new ArrayList<Challenge>() : new ArrayList<>(saved.entries());
                long now = clock.millis();
                entries.removeIf(c -> c.expiresAt() <= now);
                if (entries.size() >= MAX_PREPARED) entries.remove(0);
                var challenge = new Challenge(randomValue(), null, now + TTL);
                entries.add(challenge);
                session.setAttribute(PREPARED, new Prepared(entries));
                return challenge.nonce();
            } catch (IllegalStateException expired) { throw GoogleCredentialVerifier.invalid(); }
        }
    }

    Challenge takePrepared(HttpSession session, String nonce) {
        if (session == null || nonce == null || nonce.length() != 43) throw GoogleCredentialVerifier.invalid();
        synchronized (session) {
            try {
                var saved = (Prepared) session.getAttribute(PREPARED);
                if (saved == null || session.getAttribute(LoginSession.USER_ID) != null) throw GoogleCredentialVerifier.invalid();
                var entries = new ArrayList<>(saved.entries());
                var challenge = entries.stream().filter(c -> c.nonce().equals(nonce)).findFirst()
                        .orElseThrow(GoogleCredentialVerifier::invalid);
                entries.remove(challenge);
                if (entries.isEmpty()) session.removeAttribute(PREPARED);
                else session.setAttribute(PREPARED, new Prepared(entries));
                if (challenge.expiresAt() <= clock.millis()) throw GoogleCredentialVerifier.invalid();
                return challenge;
            } catch (IllegalStateException expired) { throw GoogleCredentialVerifier.invalid(); }
        }
    }

    String issue(HttpSession session, Purpose purpose, Long owner) {
        String nonce = randomValue();
        synchronized (session) {
            try {
                if (purpose != Purpose.LOGIN && (owner == null || !owner.equals(session.getAttribute(LoginSession.USER_ID))))
                    throw GoogleCredentialVerifier.invalid();
                if (purpose == Purpose.LOGIN || purpose == Purpose.LINK) session.removeAttribute(PENDING);
                session.setAttribute(PREFIX + purpose, new Challenge(nonce, owner, clock.millis() + TTL));
            } catch (IllegalStateException expired) { throw GoogleCredentialVerifier.invalid(); }
        }
        return nonce;
    }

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

    void consumePair(HttpSession session, Long owner, String nonce) {
        if (session == null || owner == null) throw GoogleCredentialVerifier.invalid();
        synchronized (session) {
            try {
                String key = PREFIX + Purpose.PAIR;
                Challenge current = (Challenge) session.getAttribute(key);
                if (current == null || !owner.equals(current.owner()) || !owner.equals(session.getAttribute(LoginSession.USER_ID)))
                    throw GoogleCredentialVerifier.invalid();
                match(current, nonce);
                session.removeAttribute(key);
            } catch (IllegalStateException expired) { throw GoogleCredentialVerifier.invalid(); }
        }
    }

    private String randomValue() {
        byte[] buf = new byte[32];
        random.nextBytes(buf);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
    }

    record PendingLogin(String ticket, Purpose purpose, Long userId, Long pairId, String subject, String email, long expiresAt) implements Serializable {
        @Override public String toString() { return "PendingLogin [redacted]"; }
    }

    PendingLogin begin(HttpSession session, Long userId, VerifiedGoogleIdentity identity) {
        return begin(session, userId, null, identity);
    }

    PendingLogin begin(HttpSession session, Long userId, Long pairId, VerifiedGoogleIdentity identity) {
        return begin(session, Purpose.LOGIN, userId, pairId, identity);
    }

    PendingLogin beginLink(HttpSession session, Long userId, VerifiedGoogleIdentity identity) {
        return begin(session, Purpose.LINK, userId, null, identity);
    }

    private PendingLogin begin(HttpSession session, Purpose purpose, Long userId, Long pairId, VerifiedGoogleIdentity identity) {
        PendingLogin pending = new PendingLogin(randomValue(), purpose, userId, pairId, identity.subject(),
                AuthService.normalizeEmail(identity.verifiedEmail()), clock.millis() + TTL);
        session.setAttribute(PENDING, pending);
        return pending;
    }

    PendingLogin pending(HttpSession session, String ticket) {
        return pending(session, ticket, Purpose.LOGIN);
    }

    PendingLogin pending(HttpSession session, String ticket, Purpose purpose) {
        PendingLogin pending = (PendingLogin) session.getAttribute(PENDING);
        if (pending == null || pending.purpose() != purpose) return null;
        if (pending.expiresAt() <= clock.millis()) {
            session.removeAttribute(PENDING);
            return null;
        }
        if (ticket == null || ticket.length() != pending.ticket().length() || !MessageDigest.isEqual(
                pending.ticket().getBytes(StandardCharsets.US_ASCII), ticket.getBytes(StandardCharsets.UTF_8))) return null;
        return pending;
    }

    void finish(HttpSession session) {
        session.removeAttribute(PENDING);
    }

    void match(Challenge expected, String supplied) {
        if (supplied == null || expected.expiresAt() <= clock.millis() || !MessageDigest.isEqual(
                expected.nonce().getBytes(StandardCharsets.US_ASCII), supplied.getBytes(StandardCharsets.UTF_8)))
            throw GoogleCredentialVerifier.invalid();
    }
}
