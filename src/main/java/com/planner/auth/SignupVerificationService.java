package com.planner.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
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
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.planner.notification.ReminderMailer;

import jakarta.annotation.PreDestroy;

@Service
public class SignupVerificationService {
    private static final Logger log = LoggerFactory.getLogger(SignupVerificationService.class);
    private final ReminderMailer mailer;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final LoginAttemptLimiter sends;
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

    public SignupVerificationService(ReminderMailer mailer, PasswordEncoder encoder, Clock clock) {
        this.mailer = mailer;
        this.encoder = encoder;
        this.clock = clock;
        this.sends = new LoginAttemptLimiter(clock);
        random.nextBytes(secret);
        workers.allowCoreThreadTimeOut(true);
    }

    boolean enabled() { return mailer.isVerificationMailAvailable(); }

    synchronized boolean request(String email, String rawPassword, String nickname) {
        if (!enabled()) return false;
        Instant now = clock.instant();
        Challenge previous = challenges.get(email);
        if (previous != null && now.isBefore(previous.created.plusSeconds(60))) return false;
        if (challenges.size() >= 10_000 || sends.checkEmailAndCount(email) != null) return false;
        String passwordHash = encoder.encode(rawPassword);
        String code = nextCode(email, previous);
        Challenge challenge = new Challenge(now, digest(email, code), passwordHash, nickname);
        challenges.put(email, challenge);
        try {
            workers.execute(() -> deliver(email, challenge, code));
        } catch (RejectedExecutionException full) {
            challenges.remove(email, challenge);
            return false;
        }
        return true;
    }

    private String nextCode(String email, Challenge previous) {
        String code;
        do {
            code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        } while (previous != null && MessageDigest.isEqual(previous.digest, digest(email, code)));
        return code;
    }

    private void deliver(String email, Challenge challenge, String code) {
        try {
            // 발송함에 기록되는 순간 바로 확인 요청이 와도 틈이 없도록, 발송함을 쓰는 경우에는
            // 기록 전에 전달 표시를 먼저 세운다. 운영(발송함 끔)에서는 SMTP 가 성공한 뒤에만 세운다.
            boolean outbox = mailer.outboxEnabled();
            synchronized (this) {
                if (challenges.get(email) != challenge || challenge.expired(clock.instant())) return;
                if (outbox) challenge.delivered = true;
            }
            mailer.sendSignupCode(email, code);
            if (!outbox) {
                synchronized (this) {
                    if (challenges.get(email) == challenge && !challenge.expired(clock.instant())) {
                        challenge.delivered = true;
                    }
                }
            }
        } catch (RuntimeException failed) {
            // SMTP 예외 본문에는 인증번호가 들어 있을 수 있으므로 내용 대신 예외 종류만 남긴다.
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
