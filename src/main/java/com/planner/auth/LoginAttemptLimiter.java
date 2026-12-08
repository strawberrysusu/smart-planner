package com.planner.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

// 로그인 시도 제한. 비밀번호를 계속 바꿔 가며 넣어 보는 공격을 늦춘다.
//
// 규칙
// - 같은 이메일로 15분 안에 5번 시도하면, 그 15분이 끝날 때까지 그 이메일의 로그인을 막는다
// - 같은 IP(접속한 곳의 주소)에서 15분 안에 100번 시도하면, 그 IP 의 로그인을 막는다 (여러 이메일을 바꿔 가며 넣어 보는 경우)
//   학원처럼 여럿이 같은 IP 로 나가면, 성공한 로그인은 빼 주지만 여러 사람의 틀린 시도(오타, 가입 전 로그인)는 한데 쌓인다.
//   예전에는 20번이라 반 전체의 오타만으로도 그 IP 전체가 15분 동안 막혔다 (독립 리뷰 A3·D7). 그래서 넉넉히 100번으로 올렸다.
//   한 사람이 쏟아붓는 것은 앞의 nginx 가 IP 하나당 1분에 60번으로 먼저 막는다 (deploy/nginx). 다만 누가 일부러 100번을 틀리면
//   그 IP 의 다른 사람들도 15분 동안 로그인하지 못한다 (남은 약점, docs/explain/07-deploy.md)
// - 로그인에 성공하면 그 이메일의 횟수는 지우고, IP 의 횟수에서는 이번 한 번을 뺀다
// - 막혀 있는 동안의 시도는 비밀번호를 비교하지 않고 바로 돌려보낸다 (횟수도 늘리지 않는다)
//
// 기록은 서버 메모리에만 있다. 서버를 다시 켜면 지워진다. 서버가 한 대라서 이것으로 충분하다
@Component
public class LoginAttemptLimiter {

    public static final int EMAIL_LIMIT = 5;
    public static final int IP_LIMIT = 100;
    static final Duration WINDOW = Duration.ofMinutes(15);

    // 기록이 이만큼 쌓이면 시간이 지난 기록을 지운다 (메모리가 끝없이 늘지 않게)
    private static final int CLEAN_UP_SIZE = 10_000;
    // 이메일은 앞 100자만 기록한다. 가입할 때 100자가 넘는 이메일은 받지 않으므로 그보다 긴 이메일은 어차피 틀린 것이고,
    // 아주 긴 글자를 보내서 서버 메모리를 채우는 일을 막는다
    private static final int EMAIL_KEY_MAX = 100;

    // 한 이메일(또는 한 IP)의 시도 기록: 몇 번 했는지, 첫 시도가 언제였는지
    private record Attempts(int count, Instant firstAt) {
    }

    private final Clock clock;
    private final Map<String, Attempts> byEmail = new HashMap<>();
    private final Map<String, Attempts> byIp = new HashMap<>();

    public LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    // 비밀번호를 비교하기 전에 부른다.
    // 막혀 있으면 풀릴 때까지 남은 시간을 돌려준다. 아니면 이번 시도를 한 번 세고 null 을 돌려준다.
    // 여러 요청이 동시에 와도 횟수가 꼬이지 않도록 synchronized(한 번에 하나씩)로 처리한다. 안에서는 표만 고치므로 금방 끝난다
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

    // 로그인에 성공했을 때 부른다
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

    // 15분 안에 정한 횟수를 다 썼으면 남은 시간, 아니면 null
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
