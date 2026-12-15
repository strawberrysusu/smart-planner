package com.planner.common;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

public class AttemptLimiter {

    private static final int CLEAN_UP_SIZE = 10_000;
    private static final int KEY_MAX = 100;

    private record Attempts(int count, Instant firstAt) {
    }

    private final Clock clock;
    private final int limit;
    private final Duration window;
    private final Map<String, Attempts> attempts = new HashMap<>();

    public AttemptLimiter(Clock clock, int limit, Duration window) {
        this.clock = clock;
        this.limit = limit;
        this.window = window;
    }

    public int getLimit() {
        return limit;
    }

    public synchronized Duration checkAndCount(String key) {
        key = shorten(key);
        Instant now = clock.instant();
        if (attempts.size() >= CLEAN_UP_SIZE) {
            attempts.values().removeIf(a -> isExpired(a, now));
        }
        Attempts old = attempts.get(key);
        if (old != null && !isExpired(old, now)) {
            if (old.count() >= limit) {
                return Duration.between(now, old.firstAt().plus(window));
            }
            attempts.put(key, new Attempts(old.count() + 1, old.firstAt()));
            return null;
        }
        attempts.put(key, new Attempts(1, now));
        return null;
    }

    public synchronized Duration waitTime(String key) {
        Attempts old = attempts.get(shorten(key));
        Instant now = clock.instant();
        if (old == null || isExpired(old, now) || old.count() < limit) {
            return null;
        }
        return Duration.between(now, old.firstAt().plus(window));
    }

    public synchronized void forget(String key) {
        attempts.remove(shorten(key));
    }

    public synchronized void undo(String key) {
        key = shorten(key);
        Attempts old = attempts.get(key);
        if (old == null) {
            return;
        }
        if (old.count() <= 1) {
            attempts.remove(key);
        } else {
            attempts.put(key, new Attempts(old.count() - 1, old.firstAt()));
        }
    }

    private boolean isExpired(Attempts a, Instant now) {
        return !now.isBefore(a.firstAt().plus(window));
    }

    private static String shorten(String key) {
        return key.length() > KEY_MAX ? key.substring(0, KEY_MAX) : key;
    }

}
