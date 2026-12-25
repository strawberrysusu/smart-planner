package com.planner.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

@Component
public class LoginAttemptLimiter {

    public static final int EMAIL_LIMIT = 5;
    public static final int IP_LIMIT = 100;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private static final int CLEAN_UP_SIZE = 10_000;
    private static final int EMAIL_KEY_MAX = 100;

    private record Attempts(int count, Instant firstAt) {
    }

    private final Clock clock;
    private final Map<String, Attempts> byEmail = new HashMap<>();
    private final Map<String, Attempts> byIp = new HashMap<>();

    public LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    public synchronized Duration checkAndCount(String email, String ip) {
        email = emailKey(email);
        Instant now = clock.instant();
        cleanUpIfLarge(now);

        Duration emailWait = waitTime(byEmail.get(email), EMAIL_LIMIT, now);
        Duration ipWait = waitTime(byIp.get(ip), IP_LIMIT, now);
        if (emailWait != null || ipWait != null) {
            return longer(emailWait, ipWait);
        }

        count(byEmail, email, now);
        count(byIp, ip, now);
        return null;
    }

    public synchronized Duration checkEmailAndCount(String email) {
        email = emailKey(email);
        Instant now = clock.instant();
        cleanUpIfLarge(now);
        Duration emailWait = waitTime(byEmail.get(email), EMAIL_LIMIT, now);
        if (emailWait != null) {
            return emailWait;
        }
        count(byEmail, email, now);
        return null;
    }

    public synchronized void loginSucceeded(String email, String ip) {
        byEmail.remove(emailKey(email));

        Attempts attempts = byIp.get(ip);
        if (attempts != null) {
            if (attempts.count() <= 1) {
                byIp.remove(ip);
            } else {
                byIp.put(ip, new Attempts(attempts.count() - 1, attempts.firstAt()));
            }
        }
    }

    // 메일로 본인을 확인하고 비밀번호를 새로 만든 회원이 예전에 틀린 횟수 때문에 막히지 않게 한다.
    public synchronized void passwordReset(String email) {
        byEmail.remove(emailKey(email));
    }

    private Duration waitTime(Attempts attempts, int limit, Instant now) {
        if (attempts == null || attempts.count() < limit) {
            return null;
        }
        Instant until = attempts.firstAt().plus(WINDOW);
        if (!now.isBefore(until)) {
            return null;
        }
        return Duration.between(now, until);
    }

    private void count(Map<String, Attempts> map, String key, Instant now) {
        Attempts old = map.get(key);
        if (old == null || isExpired(old, now)) {
            map.put(key, new Attempts(1, now));
        } else {
            map.put(key, new Attempts(old.count() + 1, old.firstAt()));
        }
    }

    private boolean isExpired(Attempts attempts, Instant now) {
        return !now.isBefore(attempts.firstAt().plus(WINDOW));
    }

    private void cleanUpIfLarge(Instant now) {
        if (byEmail.size() >= CLEAN_UP_SIZE) {
            byEmail.values().removeIf(attempts -> isExpired(attempts, now));
        }
        if (byIp.size() >= CLEAN_UP_SIZE) {
            byIp.values().removeIf(attempts -> isExpired(attempts, now));
        }
    }

    private static String emailKey(String email) {
        return email.length() > EMAIL_KEY_MAX ? email.substring(0, EMAIL_KEY_MAX) : email;
    }

    private static Duration longer(Duration a, Duration b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        return a.compareTo(b) >= 0 ? a : b;
    }

}
