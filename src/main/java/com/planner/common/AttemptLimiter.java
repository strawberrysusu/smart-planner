package com.planner.common;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

// 시도 횟수 제한 하나. "같은 열쇠(key)로 정한 시간 안에 정한 횟수까지"를 센다.
// 예: 비밀번호 바꾸기의 "지금 비밀번호 확인"은 회원 번호를 열쇠로 15분에 5번까지.
//
// - checkAndCount: 무거운 확인(BCrypt 등)을 하기 "전에" 부른다. 막혀 있으면 풀릴 때까지 남은 시간을 돌려주고,
//   아니면 이번 시도를 한 번 세고 null 을 돌려준다. 먼저 세기 때문에, 같은 순간에 많이 보내도 정한 횟수를 넘겨서 확인하지 못한다
// - forget: 맞게 확인됐을 때 그 열쇠의 기록을 지운다 (맞힌 사람은 다시 처음부터)
// - 막혀 있는 동안의 시도는 세지 않는다. 그래서 첫 시도에서 정한 시간이 지나면 바로 풀린다
//
// 기록은 서버 메모리에만 있다. 서버를 다시 켜면 지워진다 (서버가 한 대라서 이것으로 충분하다).
// 여러 요청이 동시에 와도 횟수가 꼬이지 않도록 synchronized(한 번에 하나씩)로 처리한다. 안에서는 표만 고치므로 금방 끝난다
public class AttemptLimiter {

    // 기록이 이만큼 쌓이면 시간이 지난 기록을 지운다 (메모리가 끝없이 늘지 않게)
    private static final int CLEAN_UP_SIZE = 10_000;
    // 열쇠는 앞 100자만 쓴다 (아주 긴 글자를 보내서 메모리를 채우는 일을 막는다)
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

    // 막혀 있으면 남은 시간, 아니면 이번 시도를 세고 null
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

    // 막혀 있는지만 본다 (세지 않는다). 막혀 있으면 남은 시간, 아니면 null
    public synchronized Duration waitTime(String key) {
        Attempts old = attempts.get(shorten(key));
        Instant now = clock.instant();
        if (old == null || isExpired(old, now) || old.count() < limit) {
            return null;
        }
        return Duration.between(now, old.firstAt().plus(window));
    }

    // 그 열쇠의 기록을 지운다
    public synchronized void forget(String key) {
        attempts.remove(shorten(key));
    }

    // 이번 한 번을 뺀다 (센 시도가 "틀린 시도"가 아니었을 때. 예: 맞는 초대 코드로 팀에 들어감)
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
