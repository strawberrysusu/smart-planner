package com.planner.auth;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.planner.notification.ReminderMailer;
import com.planner.user.User;
import com.planner.user.UserRepository;

@Service
public class SettingsEmailCode {
    private final UserRepository users;
    private final GoogleIdentityRepository identities;
    private final SocialIdentityRepository social;
    private final ReminderMailer mailer;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final byte[] secret = new byte[32];
    private final Map<Long, Challenge> challenges = new HashMap<>();

    private static final class Challenge {
        final Instant created;
        final byte[] owner;
        final byte[] digest;
        boolean delivered;
        boolean cleared;

        Challenge(Instant created, byte[] owner, byte[] digest) {
            this.created = created;
            this.owner = owner;
            this.digest = digest;
        }

        boolean expired(Instant now) { return !now.isBefore(created.plusSeconds(300)); }
    }

    public SettingsEmailCode(UserRepository users, GoogleIdentityRepository identities, SocialIdentityRepository social,
            ReminderMailer mailer, Clock clock) {
        this.users = users;
        this.identities = identities;
        this.social = social;
        this.mailer = mailer;
        this.clock = clock;
        random.nextBytes(secret);
    }

    record Links(boolean google, boolean social) {
        boolean emailAllowed() { return google || social; }
    }

    Links links(long userId) {
        return new Links(identities.existsByUser_Id(userId), social.existsByUser_Id(userId));
    }

    public boolean available() {
        try {
            return mailer.hasSmtpSender();
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    public String send(LoginSession.Principal principal) {
        if (!available()) return "REAUTH_MAIL";
        String email = registeredEmail(principal);
        byte[] owner = owner(principal);
        if (email == null || owner == null) return "REAUTH_MAIL";
        Long id = principal.userId();
        Challenge pending;
        String code;
        synchronized (challenges) {
            Instant now = clock.instant();
            Challenge last = challenges.get(id);
            if (last != null && now.isBefore(last.created.plusSeconds(60))) return "REAUTH_SEND_LIMIT";
            if (last == null && challenges.size() >= 10_000) return "REAUTH_SEND_LIMIT";
            byte[] digest;
            do {
                code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
                digest = mac("settings-code:" + id + ":" + email + ":" + code);
            } while (last != null && MessageDigest.isEqual(last.digest, digest));
            pending = new Challenge(now, owner, digest);
            challenges.put(id, pending);
        }
        try {
            mailer.sendSettingsReauth(email, code);
        } catch (RuntimeException failed) {
            return "REAUTH_MAIL";
        }
        byte[] current = owner(principal);
        synchronized (challenges) {
            if (challenges.get(id) != pending || pending.cleared || pending.expired(clock.instant())
                    || !MessageDigest.isEqual(owner, current)) return "REAUTH_MAIL";
            pending.delivered = true;
            return null;
        }
    }

    public boolean consume(LoginSession.Principal principal, String code) {
        if (code == null || !code.matches("[0-9]{6}")) return false;
        String email = registeredEmail(principal);
        byte[] owner = owner(principal);
        if (email == null || owner == null) return false;
        Long id = principal.userId();
        byte[] digest = mac("settings-code:" + id + ":" + email + ":" + code);
        synchronized (challenges) {
            Challenge challenge = challenges.get(id);
            if (challenge == null || !challenge.delivered || challenge.cleared || challenge.expired(clock.instant())
                    || !MessageDigest.isEqual(challenge.owner, owner)
                    || !MessageDigest.isEqual(challenge.digest, digest)) return false;
            challenge.cleared = true;
            return true;
        }
    }

    public void clear(LoginSession.Principal principal) {
        byte[] owner = owner(principal);
        if (owner == null) return;
        synchronized (challenges) {
            Challenge challenge = challenges.get(principal.userId());
            if (challenge != null && MessageDigest.isEqual(challenge.owner, owner)) challenge.cleared = true;
        }
    }

    private String registeredEmail(LoginSession.Principal principal) {
        if (principal == null || principal.userId() == null || principal.session() == null
                || !links(principal.userId()).emailAllowed()) return null;
        User user = users.findById(principal.userId()).orElse(null);
        if (user == null || !user.isEmailVerified() || user.isDeletionPending()
                || user.getSessionVersion() != principal.version()) return null;
        String email = user.getEmail();
        return email == null || email.isBlank() ? null : email;
    }

    private byte[] owner(LoginSession.Principal principal) {
        if (principal == null || principal.userId() == null || principal.session() == null) return null;
        var session = principal.session();
        synchronized (session) {
            try {
                if (!principal.userId().equals(session.getAttribute(LoginSession.USER_ID))
                        || !Integer.valueOf(principal.version()).equals(session.getAttribute(LoginSession.SESSION_VERSION))) {
                    return null;
                }
                return mac("settings-owner:" + principal.userId() + ":" + principal.version() + ":" + session.getId());
            } catch (IllegalStateException invalidated) {
                return null;
            }
        }
    }

    private byte[] mac(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }

    @Scheduled(fixedDelay = 60_000)
    void purge() {
        synchronized (challenges) {
            Instant now = clock.instant();
            challenges.values().removeIf(challenge -> challenge.expired(now));
        }
    }
}
