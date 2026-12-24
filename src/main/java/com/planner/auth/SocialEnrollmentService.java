package com.planner.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.planner.common.AttemptLimiter;
import com.planner.common.RuleException;
import com.planner.notification.ReminderMailer;
import com.planner.user.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class SocialEnrollmentService {
    private final SocialAccountService accounts;
    private final ReminderMailer mailer;
    private final Clock clock;
    private final LoginAttemptLimiter sends;
    private final AttemptLimiter burst;
    private final AttemptLimiter daily;
    private final SecureRandom random = new SecureRandom();
    private final byte[] secret = new byte[32];
    private final Map<String, Challenge> challenges = new HashMap<>();

    private static final class Challenge {
        final String provider;
        final String subject;
        final String ticket;
        final Instant created;
        final byte[] digest;
        final SocialAccountService.Recipient recipient;
        boolean delivered;
        int attempts = 5;

        Challenge(String provider, String subject, String ticket, Instant created, byte[] digest,
                SocialAccountService.Recipient recipient) {
            this.provider = provider;
            this.subject = subject;
            this.ticket = ticket;
            this.created = created;
            this.digest = digest;
            this.recipient = recipient;
        }

        boolean expired(Instant now) { return !now.isBefore(created.plusSeconds(600)); }
    }

    public SocialEnrollmentService(SocialAccountService accounts, ReminderMailer mailer, Clock clock,
            @Value("${planner.signup.mails-per-ip.burst:40}") int burst,
            @Value("${planner.signup.mails-per-ip.daily:150}") int daily) {
        this.accounts = accounts;
        this.mailer = mailer;
        this.clock = clock;
        this.sends = new LoginAttemptLimiter(clock);
        this.burst = new AttemptLimiter(clock, burst, Duration.ofMinutes(10));
        this.daily = new AttemptLimiter(clock, daily, Duration.ofDays(1));
        random.nextBytes(secret);
    }

    boolean enabled() { return mailer.isVerificationMailAvailable(); }

    void send(String provider, String subject, String rawEmail, String remoteAddr, String challengeId) {
        if (!enabled()) throw unavailable();
        SocialAccountService.key(provider, subject);
        if (challengeId == null || challengeId.isBlank()) throw invalid();
        String email = email(rawEmail);
        String code;
        Challenge challenge;
        synchronized (this) {
            Instant now = clock.instant();
            Challenge previous = challenges.get(email);
            if ((previous != null && now.isBefore(previous.created.plusSeconds(60)))
                    || challenges.size() >= 10_000 || burst.checkAndCount(remoteAddr) != null
                    || daily.checkAndCount(remoteAddr) != null || sends.checkEmailAndCount(email) != null) {
                throw new RuleException(HttpStatus.TOO_MANY_REQUESTS, "인증번호 요청이 많아요. 잠시 후 다시 시도해 주세요.");
            }
            do {
                code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
            } while (previous != null && MessageDigest.isEqual(previous.digest, digest(email, code)));
            challenge = new Challenge(provider, subject, challengeId, now, digest(email, code), accounts.recipient(email));
            challenges.put(email, challenge);
        }
        // 가입 여부와 관계없이 같은 메일을 보내고, 발송이 끝난 코드만 확인한다.
        try {
            mailer.sendSocialEnrollmentCode(email, provider, code);
        } catch (RuntimeException failure) {
            synchronized (this) { challenges.remove(email, challenge); }
            throw unavailable();
        }
        synchronized (this) { challenge.delivered = true; }
    }

    User confirm(String provider, String subject, String rawEmail, String code, String challengeId) {
        if (!enabled()) throw unavailable();
        String email = email(rawEmail);
        Challenge challenge;
        synchronized (this) {
            challenge = challenges.get(email);
            if (challenge == null || !challenge.delivered || challenge.expired(clock.instant()) || challenge.attempts <= 0
                    || !challenge.provider.equals(provider) || !challenge.subject.equals(subject)
                    || !challenge.ticket.equals(challengeId)) throw invalid();
            challenge.attempts--;
            if (code == null || !code.matches("[0-9]{6}")
                    || !MessageDigest.isEqual(challenge.digest, digest(email, code))) throw invalid();
            challenge.attempts = 0;
        }
        return accounts.enroll(provider, subject, email, challenge.recipient);
    }

    @Scheduled(fixedDelay = 60_000)
    synchronized void purge() {
        Instant now = clock.instant();
        challenges.values().removeIf(challenge -> challenge.expired(now));
    }

    private byte[] digest(String email, String code) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(secret);
            return digest.digest((email + ":" + code).getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }

    private static String email(String raw) {
        if (raw == null || raw.trim().length() > 100 || !SignupValidator.looksLikeEmail(raw.trim())) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "이메일 형식을 확인해 주세요.");
        }
        return AuthService.normalizeEmail(raw);
    }

    private static RuleException invalid() {
        return new RuleException(HttpStatus.BAD_REQUEST, "인증번호가 올바르지 않거나 만료됐어요. 5회 실패하면 다시 요청해 주세요.");
    }

    private static RuleException unavailable() {
        return new RuleException(HttpStatus.SERVICE_UNAVAILABLE, "인증 메일을 보낼 수 없어요. 잠시 후 다시 시도해 주세요.");
    }
}
