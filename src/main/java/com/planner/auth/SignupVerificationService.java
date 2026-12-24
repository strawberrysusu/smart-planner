package com.planner.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.planner.common.AttemptLimiter;
import com.planner.notification.ReminderMailer;

import jakarta.annotation.PreDestroy;

@Service
public class SignupVerificationService {
    private static final Logger log = LoggerFactory.getLogger(SignupVerificationService.class);
    private final ReminderMailer mailer;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final LoginAttemptLimiter sends;
    private final AttemptLimiter mailsPerIp;
    private final AttemptLimiter dailyMailsPerIp;
    private final SecureRandom random = new SecureRandom();
    private final byte[] secret = new byte[32];
    private final Map<String, Challenge> challenges = new HashMap<>();
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(2, 2, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(64));

    record Pending(String email, String passwordHash, String nickname) {}

    private static final class Challenge {
        final Instant created;
        final byte[] digest;
        final String passwordHash;
        final String nickname;
        boolean delivered;
        int attempts = 5;

        Challenge(Instant created, byte[] digest, String passwordHash, String nickname) {
            this.created = created;
            this.digest = digest;
            this.passwordHash = passwordHash;
            this.nickname = nickname;
        }

        boolean expired(Instant now) { return !now.isBefore(created.plusSeconds(600)); }
    }

    public SignupVerificationService(ReminderMailer mailer, PasswordEncoder encoder, Clock clock,
            @Value("${planner.signup.mails-per-ip.burst:40}") int burst,
            @Value("${planner.signup.mails-per-ip.daily:150}") int daily) {
        this.mailer = mailer;
        this.encoder = encoder;
        this.clock = clock;
        this.sends = new LoginAttemptLimiter(clock);
        this.mailsPerIp = new AttemptLimiter(clock, burst, Duration.ofMinutes(10));
        this.dailyMailsPerIp = new AttemptLimiter(clock, daily, Duration.ofHours(24));
        random.nextBytes(secret);
        workers.allowCoreThreadTimeOut(true);
    }

    boolean enabled() { return mailer.isVerificationMailAvailable(); }

    synchronized boolean request(String email, String rawPassword, String nickname, String ip) {
        if (!enabled()) return false;
        Instant now = clock.instant();
        Challenge previous = challenges.get(email);
        if (previous != null && now.isBefore(previous.created.plusSeconds(60))) return false;
        if (challenges.size() >= 10_000 || !countMail(ip)) return false;
        if (sends.checkEmailAndCount(email) != null) {
            undoMail(ip);
            return false;
        }
        String passwordHash = encoder.encode(rawPassword);
        String code = nextCode(email, previous);
        Challenge challenge = new Challenge(now, digest(email, code), passwordHash, nickname);
        challenges.put(email, challenge);
        try {
            workers.execute(() -> deliver(email, challenge, code));
        } catch (RejectedExecutionException full) {
            challenges.remove(email, challenge);
            undoMail(ip);
            return false;
        }
        return true;
    }

    // 한 PC가 하루 메일 발송량을 다 쓰지 못하게 한다. 메일을 보내지 않게 된 요청은 세지 않는다.
    private boolean countMail(String ip) {
        if (mailsPerIp.checkAndCount(ip) != null) return false;
        if (dailyMailsPerIp.checkAndCount(ip) != null) {
            mailsPerIp.undo(ip);
            return false;
        }
        return true;
    }

    private void undoMail(String ip) {
        mailsPerIp.undo(ip);
        dailyMailsPerIp.undo(ip);
    }

    private String nextCode(String email, Challenge previous) {
        String code;
        do {
            code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        } while (previous != null && MessageDigest.isEqual(previous.digest, digest(email, code)));
        return code;
    }

    private void deliver(String email, Challenge challenge, String code) {
        synchronized (this) {
            if (challenges.get(email) != challenge || challenge.expired(clock.instant())) return;
            challenge.delivered = true;
        }
        try {
            mailer.sendSignupCode(email, code);
        } catch (RuntimeException failed) {
            // 실패한 인증번호는 사용할 수 없게 되돌린다. SMTP 예외 본문에는 인증번호가 들어 있을 수 있어
            // 내용 대신 예외 종류만 남긴다.
            synchronized (this) {
                if (challenges.get(email) == challenge) challenge.delivered = false;
            }
            log.warn("회원가입 인증번호 메일 발송 실패: {}", failed.getClass().getSimpleName());
        }
    }

    synchronized Pending verify(String email, String code) {
        if (!enabled()) return null;
        Challenge challenge = challenges.get(email);
        if (challenge == null || challenge.expired(clock.instant()) || challenge.attempts == 0) return null;
        challenge.attempts--;
        if (!challenge.delivered || !MessageDigest.isEqual(challenge.digest, digest(email, code))) return null;
        challenge.attempts = 0;
        challenges.remove(email);
        return new Pending(email, challenge.passwordHash, challenge.nickname);
    }

    private byte[] digest(String email, String code) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(secret);
            return digest.digest((email + ":" + code).getBytes(StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }

    @Scheduled(fixedDelay = 60_000)
    synchronized void purge() {
        Instant now = clock.instant();
        challenges.values().removeIf(challenge -> challenge.expired(now));
    }

    @PreDestroy
    void close() { workers.shutdownNow(); }
}
