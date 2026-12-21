// ====================================================================================
// 이 파일 한눈에 보기: GoogleNonceStore.java
// ====================================================================================
// [한마디로]
// 구글 로그인을 할 때 "일회용 확인 문자열(nonce)"을 만들어서 번호표(세션)에 맡겨 두고, 나중에 구글이
// 보내 준 증명서에 그 문자열이 그대로 들어 있는지 맞춰 보는 곳이에요. 식당으로 치면, 입장할 때
// 일회용 암호를 손님에게 알려 주고, 손님이 나중에 그 암호를 정확히 대는지 확인하는 직원이에요.
//
// [왜 필요한가요]
// 누가 예전에 오간 구글 증명서를 몰래 베껴서 다시 내밀어도 통과하면 안 돼요. 증명서마다 이번에 우리
// 서버가 만든 일회용 문자열이 들어 있어야 하고, 그 문자열은 한 번만, 5분 안에만 쓸 수 있게 해요.
//
// [사이트에서 언제 실행되나요]
// 구글 계정으로 로그인하거나, 로그인한 사람이 자기 계정에 구글을 연결할 때예요. 화면(frontend 의
// api.ts)이 먼저 /api/auth/google/nonce 를 부르고, 구글 창에서 증명서를 받은 뒤
// /api/auth/google/login 이나 /api/auth/google/link 를 불러요.
//
// [앞뒤로 이어지는 파일]
// GoogleAuthController 가 이 파일의 issue, take, match 를 차례로 불러요.
// 이 파일은 LoginSession(로그인한 회원 번호를 읽을 때)과 GoogleCredentialVerifier(실패 응답을
// 만들 때)를 써요.
//
// [이 파일에 나오는 낯선 말]
// - nonce: 한 번만 쓰고 버리는 무작위 문자열이에요. 같은 증명서를 두 번 쓰지 못하게 막아 줘요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - @Component: "이 클래스의 객체를 스프링이 하나 만들어서 보관해 달라"는 이름표예요.
// - enum: 정해진 몇 가지 값만 가질 수 있는 종류예요.
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인, 로그아웃에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Serializable: 이 객체를 글자 덩어리로 바꿔 저장할 수 있다는 표시 (세션에 담아도 안전해져요)
// - SecureRandom: 예측할 수 없는 무작위 값을 만드는 자바 기본 도구
// - Clock: 지금 시각을 알려 주는 도구 (테스트에서는 가짜 시계로 바꿔 끼울 수 있어요)
// - MessageDigest: 값 두 개를 비교하는 도구. 아래 match 에서 써요.
// - Component: 위에서 말한 @Component 이름표
// - HttpSession: 세션(번호표 보관함)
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

// 일회용 확인 문자열을 만들고, 맡아 두고, 확인하는 곳이에요.
//
// @Component: 서버가 켜질 때 스프링이 이 클래스의 객체를 하나 만들어서 보관해 두고,
// GoogleAuthController 가 필요하다고 하면 그 객체를 넣어 줘요. 이 이름표를 떼면 넣어 줄 객체가
// 없어서 서버가 켜지지 않아요.
//
// (문법) final class 는 "이 클래스를 물려받아 확장할 수 없다"는 뜻이에요.
// 앞에 public 이 없어서 같은 폴더(auth) 안에서만 쓸 수 있어요.
@Component
final class GoogleNonceStore {
    // 이 문자열을 무슨 일에 쓰는지 구분하는 종류예요. 정해진 두 값만 가질 수 있어요.
    // - LOGIN: 구글로 로그인할 때
    // - LINK: 이미 로그인한 사람이 자기 계정에 구글을 연결할 때
    // 둘을 나눠 두면 "로그인용으로 받은 문자열"을 "연결용"으로 돌려쓰지 못해요.
    enum Purpose { LOGIN, LINK, PAIR }
    // 문자열의 유효 시간이에요. 5분을 밀리초(1000분의 1초) 숫자로 바꿔 둔 거예요.
    // (문법) static final 은 "객체마다 따로 갖지 않고 하나만 있으며, 한 번 정하면 못 바꾼다"예요.
    // 5분이 지나면 아래 take 가 "시간이 지났다"고 보고 거절해요.
    private static final long TTL = Duration.ofMinutes(5).toMillis();
    // 세션에 적는 칸 이름의 앞부분이에요. 이 클래스의 전체 이름(com.planner.auth.GoogleNonceStore)에
    // 점을 붙여서, 다른 코드가 쓰는 세션 칸 이름과 겹치지 않게 해요.
    private static final String PREFIX = GoogleNonceStore.class.getName() + ".";
    private static final String PENDING = PREFIX + "pendingLogin";
    // 무작위 값을 만드는 기계예요. 일반 난수(Random)와 달리 다음 값을 짐작할 수 없게 만들어져서,
    // 남이 문자열을 알아맞히지 못해요. 서버가 켜질 때 한 번 만들어서 계속 써요.
    private final SecureRandom random = new SecureRandom();
    // 지금 시각을 알려 주는 시계예요. 아래 생성자에서 넣어 받아요.
    private final Clock clock;

    // 생성자예요. 스프링이 이 객체를 만들 때 시계(Clock)를 넣어 줘요(주입).
    // 시계를 밖에서 받는 이유는, 테스트에서 가짜 시계를 끼워 "5분이 지난 상황"을 바로 만들 수 있어서예요.
    GoogleNonceStore(Clock clock) { this.clock = clock; }

    record Challenge(String nonce, Long owner, int version, long expiresAt) implements Serializable {
        @Override public String toString() { return "Challenge [redacted]"; }
    }

    private static final String PREPARED = PREFIX + "prepared";
    private static final String REAUTH = PREFIX + "reauth";
    private static final int MAX_PREPARED = 8;

    private record Prepared(ArrayList<Challenge> entries) implements Serializable {
        @Override public String toString() { return "Prepared [redacted]"; }
    }

    // 로그인 화면을 미리 연 다른 탭의 버튼이나 가입 확인을 취소하지 않는다.
    String prepareLogin(HttpSession session) {
        return prepare(session, PREPARED, null);
    }

    String prepareReauth(HttpSession session, long owner) {
        return prepare(session, REAUTH, owner);
    }

    private String prepare(HttpSession session, String key, Long owner) {
        synchronized (session) {
            try {
                if (!Objects.equals(owner, session.getAttribute(LoginSession.USER_ID))) throw GoogleCredentialVerifier.invalid();
                var saved = (Prepared) session.getAttribute(key);
                var entries = saved == null ? new ArrayList<Challenge>() : new ArrayList<>(saved.entries());
                long now = clock.millis();
                entries.removeIf(c -> c.expiresAt() <= now);
                if (entries.size() >= MAX_PREPARED) entries.remove(0);
                var challenge = new Challenge(randomValue(), owner, LoginSession.getSessionVersion(session), now + TTL);
                entries.add(challenge);
                session.setAttribute(key, new Prepared(entries));
                return challenge.nonce();
            } catch (IllegalStateException expired) { throw GoogleCredentialVerifier.invalid(); }
        }
    }

    Challenge takePrepared(HttpSession session, String nonce) {
        return takePrepared(session, nonce, PREPARED, null);
    }

    Challenge takeReauth(HttpSession session, long owner, String nonce) {
        return takePrepared(session, nonce, REAUTH, owner);
    }

    private Challenge takePrepared(HttpSession session, String nonce, String key, Long owner) {
        if (session == null || nonce == null || nonce.length() != 43) throw GoogleCredentialVerifier.invalid();
        synchronized (session) {
            try {
                var saved = (Prepared) session.getAttribute(key);
                if (saved == null || !Objects.equals(owner, session.getAttribute(LoginSession.USER_ID)))
                    throw GoogleCredentialVerifier.invalid();
                var entries = new ArrayList<>(saved.entries());
                var challenge = entries.stream().filter(c -> c.nonce().equals(nonce)).findFirst()
                        .orElseThrow(GoogleCredentialVerifier::invalid);
                entries.remove(challenge);
                if (entries.isEmpty()) session.removeAttribute(key);
                else session.setAttribute(key, new Prepared(entries));
                if (challenge.expiresAt() <= clock.millis() || !Objects.equals(owner, challenge.owner())
                        || challenge.version() != LoginSession.getSessionVersion(session)) throw GoogleCredentialVerifier.invalid();
                return challenge;
            } catch (IllegalStateException expired) { throw GoogleCredentialVerifier.invalid(); }
        }
    }

    String issue(HttpSession session, Purpose purpose, Long owner) {
        String nonce = randomValue();
        // (문법) synchronized (session) { ... } 는 "한 번에 한 요청만 이 안에 들어올 수 있다"예요.
        synchronized (session) {
            // 세션이 이미 끝난 상태(로그아웃, 시간 만료)에서 세션을 만지면 IllegalStateException 이
            // 나는데, 아래 catch 가 받아서 "인증 실패(401)"로 바꿔 줘요.
            try {
                // 연결(LINK)은 로그인한 사람만 할 수 있어요. owner 가 비었거나, 이 번호표의 회원
                // 번호(LoginSession.USER_ID 칸)와 다르면 남의 계정에 연결하려는 것이라 막아요.
                // (문법) && 는 "그리고", || 는 "또는", ! 는 "아니다"예요.
                if (purpose != Purpose.LOGIN && (owner == null || !owner.equals(session.getAttribute(LoginSession.USER_ID))))
                    throw GoogleCredentialVerifier.invalid();
                // 문자열, 주인, 만료 시각(지금 + 5분)을 묶어 세션에 적어요. 칸 이름은 앞부분(PREFIX)에
                // 용도(LOGIN 이나 LINK)를 붙여서 용도마다 한 건씩만 있게 해요. 새로 받으면 옛것을 덮어써요.
                if (purpose == Purpose.LOGIN || purpose == Purpose.LINK) session.removeAttribute(PENDING);
                session.setAttribute(PREFIX + purpose,
                        new Challenge(nonce, owner, LoginSession.getSessionVersion(session), clock.millis() + TTL));
            // 세션이 끝나 있었던 경우예요. 어떤 이유인지 알려 주지 않고 같은 인증 실패로 답해요.
            } catch (IllegalStateException expired) { throw GoogleCredentialVerifier.invalid(); }
        }
        return nonce;
    }

    // ------------------------------------------------------------------------------
    // take: 맡겨 둔 문자열을 꺼내서 쓰고 지우기
    // ------------------------------------------------------------------------------
    // [하는 일] 세션에서 일회용 문자열 한 건을 꺼내고 바로 지워요. 꺼낸 것이 쓸 수 있는 것인지도 살펴요.
    // [언제 불리나요] 화면이 구글 증명서를 /login 이나 /link 로 보내면, 증명서를 확인하기 전에
    //   GoogleAuthController 의 verify 메서드가 먼저 불러요.
    // [받는 것] session, purpose, owner = issue 때와 같아요.
    // [돌려주는 것] 문제가 없으면 꺼낸 Challenge. 없거나, 주인이 다르거나, 5분이 지났으면 401 예외예요.
    // 원래 영어 주석의 뜻: 서명을 확인하기 전에 먼저 지워요. 그래야 엉터리 증명서를 보내도 같은
    // 문자열을 동시에 쓰거나 다시 쓰지 못해요. (실패해도 한 번 쓴 것으로 쳐요.)
    Challenge take(HttpSession session, Purpose purpose, Long owner) {
        // 번호표가 아예 없으면(세션이 없으면) 맡겨 둔 것도 없으니 바로 거절해요.
        if (session == null) throw GoogleCredentialVerifier.invalid();
        synchronized (session) {
            try {
            // 꺼내자마자 지워요. 아래에서 거절하는 경우에도 이미 지워진 상태라서 재사용이 안 돼요.
            // (문법) (Challenge) 는 "꺼낸 값을 Challenge 종류로 보겠다"는 표시예요.
                Challenge challenge = (Challenge) session.getAttribute(PREFIX + purpose);
                session.removeAttribute(PREFIX + purpose);
                // 거절하는 경우는 셋이에요. 1) 맡겨 둔 것이 없음 2) 받은 사람(owner)이 지금 사람과 다름
                // 3) 만료 시각이 지났음. Objects.equals 는 null 끼리도 안전하게 같은지 비교해요.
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

    // ------------------------------------------------------------------------------
    // match: 증명서 속 문자열과 맡겨 둔 문자열 맞춰 보기
    // ------------------------------------------------------------------------------
    // [하는 일] 구글 증명서에서 나온 문자열(supplied)이 서버가 만들어 둔 것(expected)과 같은지 봐요.
    // [언제 불리나요] 구글 증명서의 서명 확인이 끝난 뒤 GoogleAuthController 의 verify 가 불러요.
    // [받는 것] expected = take 로 꺼낸 것, supplied = 증명서 안에 들어 있던 문자열
    // [돌려주는 것] 같으면 아무 일도 없이 끝나요. 다르면 401 예외예요.
    void match(Challenge expected, String supplied) {
        // 거절하는 경우는 셋이에요. 증명서에 문자열이 없음 / 그 사이 만료됨 / 두 문자열이 다름.
        // MessageDigest.isEqual 은 두 값이 다른 곳을 찾아도 걸리는 시간이 같게 비교해요. 시간 차이로
        // 정답을 조금씩 알아내는 공격을 막으려는 거예요. 그래서 글자 비교(equals)를 쓰지 않았어요.
        if (supplied == null || expected.expiresAt() <= clock.millis() || !MessageDigest.isEqual(
                expected.nonce().getBytes(StandardCharsets.US_ASCII), supplied.getBytes(StandardCharsets.UTF_8)))
            throw GoogleCredentialVerifier.invalid();
    }
}
