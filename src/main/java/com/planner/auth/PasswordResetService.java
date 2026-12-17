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
import org.springframework.transaction.support.TransactionTemplate;

import com.planner.notification.ReminderMailer;
import com.planner.user.User;
import com.planner.user.UserRepository;

import jakarta.annotation.PreDestroy;

@Service
public class PasswordResetService {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private final UserRepository users;
    private final ReminderMailer mailer;
    private final PasswordEncoder encoder;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final LoginAttemptLimiter sends;
    private final SecureRandom random = new SecureRandom();
    private final byte[] secret = new byte[32];
    private final Map<String, Challenge> challenges = new HashMap<>();
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(2, 2, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(64));

    private record Account(Long id, int version) {}
    private static final class Challenge {
        final Instant created;
        final byte[] digest;
        Account recipient;
        int attempts = 5;

        Challenge(Instant created, byte[] digest) {
            this.created = created;
            this.digest = digest;
        }

        boolean expired(Instant now) { return !now.isBefore(created.plusSeconds(600)); }
    }

    public PasswordResetService(UserRepository users, ReminderMailer mailer, PasswordEncoder encoder,
            TransactionTemplate transaction, Clock clock) {
        this.users = users;
        this.mailer = mailer;
        this.encoder = encoder;
        this.transaction = transaction;
        this.clock = clock;
        this.sends = new LoginAttemptLimiter(clock);
        random.nextBytes(secret);
        workers.allowCoreThreadTimeOut(true);
    }

    boolean enabled() { return mailer.isVerificationMailAvailable(); }

    synchronized boolean request(String email, String ip) {
        if (!enabled()) return false;
        Instant now = clock.instant();
        Challenge previous = challenges.get(email);
        if (previous != null && now.isBefore(previous.created.plusSeconds(60))) return false;
        if (challenges.size() >= 10_000 || sends.checkAndCount(email, ip) != null) return false;
        String code = nextCode(email, previous);
        Challenge challenge = new Challenge(now, digest(email, code));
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
        User user = users.findByEmail(email).orElse(null);
        if (user == null || user.isDeletionPending() || !email.equals(user.getEmail())) return;
        Account account = new Account(user.getId(), user.getSessionVersion());
        synchronized (this) {
            if (challenges.get(email) != challenge || challenge.expired(clock.instant())) return;
            challenge.recipient = account;
        }
        try {
            mailer.sendPasswordReset(user.getEmail(), code);
        } catch (RuntimeException failed) {
            synchronized (this) {
                if (challenges.get(email) == challenge && account.equals(challenge.recipient)) {
                    challenge.recipient = null;
                }
            }
            log.warn("비밀번호 재설정 인증번호 메일 발송 실패: {}", failed.getClass().getSimpleName());
        }
    }

    boolean confirm(String email, String code, String password) {
        if (!enabled()) return false;
        Account account = consume(email, code);
        if (account == null) return false;
        String hash = encoder.encode(password);
        return Boolean.TRUE.equals(transaction.execute(status -> {
            User user = users.findByIdForUpdate(account.id()).orElse(null);
            if (user == null || user.isDeletionPending() || !email.equals(user.getEmail())
                    || user.getSessionVersion() != account.version()) {
                return false;
            }
            user.changePasswordHash(hash);
            return true;
        }));
    }

    private synchronized Account consume(String email, String code) {
        Challenge challenge = challenges.get(email);
        if (challenge == null || challenge.expired(clock.instant()) || challenge.attempts == 0) return null;
        challenge.attempts--;
        if (!MessageDigest.isEqual(challenge.digest, digest(email, code)) || challenge.recipient == null) return null;
        challenge.attempts = 0;
        return challenge.recipient;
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
