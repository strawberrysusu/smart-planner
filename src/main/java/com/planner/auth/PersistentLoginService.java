// ====================================================================================
// 이 파일 한눈에 보기: PersistentLoginService.java
// ====================================================================================
// [한마디로]
// 로그인 화면의 "이 기기에서 로그인 유지"를 맡는 서비스예요. 서비스(Service)는 식당의 주방 같은
// 곳이에요. 이 기능을 켜면 브라우저에 쪽지(쿠키)를 하나 남기고, 서버 장부에는 그 쪽지의 흔적을
// 남겨요. 브라우저를 껐다 켜도 이 쪽지로 "아까 그 손님"을 알아봐요. 입장 번호표(세션)가 30분 쓰지
// 않으면 만료돼도 다시 로그인하지 않게 해 줘요.
//
// [왜 필요한가요]
// 이 파일이 없으면 브라우저를 닫거나 한참 쉴 때마다 다시 로그인해야 해요.
// 반대로 쪽지를 잃어버리거나 비밀번호를 바꿨을 때는 이 기기의 로그인을 끊어야 하는데, 그 일도 여기서 해요.
//
// [사이트에서 언제 실행되나요]
// - 로그인 화면에서 "이 기기에서 로그인 유지"에 체크하고 로그인하면 replace 가 쪽지를 새로 만들어요.
//   (이메일 로그인도 구글 로그인도 같아요. 둘 다 SessionIssuer 를 거쳐요.)
// - 사이트를 쓰는 동안 요청이 올 때마다 문지기들이 쪽지를 살펴보고, 때가 되면 renew 로 기한을 늘려요.
// - 매일 새벽 3시 23분(한국 시간)에 purgeExpired 가 기한이 지난 흔적을 지워요.
//
// [앞뒤로 이어지는 파일]
// SessionIssuer, GoogleAuthController, AuthController, LoginCheckInterceptor, LoginActivityInterceptor,
// SettingsController → 이 파일 → PersistentLoginRepository(장부), PersistentLogin(장부의 한 줄)
//
// [이 파일에 나오는 낯선 말]
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 해시(hash): 원래 값으로 되돌릴 수 없게 바꾼 값이에요. 비밀번호를 이렇게 바꿔서 저장해요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부 없던 일이 돼요.
// - @Scheduled: 정해진 때마다 저절로 실행되게 하는 이름표예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 로그인과 가입, 구글 로그인 같은 "누구인지
// 확인하는 일"을 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Duration, Instant, Clock: 시간의 길이, 어느 한순간, 지금 시각을 알려 주는 시계 (자바 기본 도구)
// - MessageDigest: 값을 해시로 바꿔 주는 자바 기본 도구. SHA-256 은 그 방식의 이름이에요.
// - SecureRandom, Base64, HexFormat: 무작위 값 만들기, 읽을 수 있는 글자로 바꾸기, 16진수 글자로 바꾸기
// - Pattern: 글자가 정해진 모양인지 검사하는 도구
// - Cookie, HttpServletRequest, HttpServletResponse: 쿠키, 요청, 응답을 나타내는 객체
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.user.User;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// @Service: "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요. 스프링이 켜질 때 객체를
// 하나 만들어 보관해 두고, 필요한 곳에 넣어 줘요.
@Service
public class PersistentLoginService {
    // 쿠키(쪽지)에 붙는 이름이에요. 브라우저가 이 이름으로 쪽지를 구분해요.
    private static final String COOKIE = "PLANNER_REMEMBER";
    // 브라우저 쪽지와 서버 장부의 기한은 같은 "굴러가는 기한"을 써요.
    // 새로 발급할 때 기한은 400일이에요. 사람이 직접 쓸 때 아래의 갱신 조건에 맞으면 기한을 다시 늘려요.
    // 이미 만들어 둔 줄은 처음 정해진 기한을 유지해요. 사용자가 화면을 쓰는 중에 정상적인 갱신을
    // 받아야만 늘어나요. 이미 만료된 줄은 계속 쓸 수 없어요.
    // (이 파일 안에서 기한 계산은 모두 이 값을 써요.)
    private static final Duration LIFETIME = Duration.ofDays(400);
    // 갱신을 묶어서 해요. 화면이 바쁘게 요청을 보낼 때마다 장부의 줄과 쿠키를 다시 쓰면 낭비라서,
    // 1시간이 지난 뒤에야 한 번 갱신해요.
    private static final Duration RENEW_INTERVAL = Duration.ofHours(1);
    // 쪽지 값의 모양이에요. 영어 대소문자, 숫자, _, - 로 된 43글자여야 해요.
    // (무작위 32바이트를 읽을 수 있는 글자로 바꾸면 43글자가 돼요.)
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
    // 예측할 수 없는 무작위 값을 만드는 도구예요.
    private final SecureRandom random = new SecureRandom();
    // 장부(persistent_logins 표)를 맡는 창고 담당이에요. 장부에는 쪽지의 해시만 있고 쪽지 값은 없어요.
    private final PersistentLoginRepository tokens;
    // 지금 시각을 알려 주는 시계예요. 테스트에서 시계를 바꿔 끼울 수 있어서 직접 시각을 묻지 않아요.
    private final Clock clock;
    // 쪽지를 HTTPS(암호화된 연결)에서만 보낼지 여부예요. 실제 서버(prod) 설정은 true 예요.
    private final boolean secure;

    // 스프링이 객체를 만들 때 부르는 생성자예요. 장부 담당과 시계는 스프링이 넣어 주고,
    // secure 는 설정 파일의 server.servlet.session.cookie.secure 값이에요. 적혀 있지 않으면 false 예요.
    // (@Value 는 "설정 파일의 이 값을 여기에 넣어 달라"는 이름표예요.)
    public PersistentLoginService(PersistentLoginRepository tokens, Clock clock,
            @Value("${server.servlet.session.cookie.secure:false}") boolean secure) {
        this.tokens = tokens;
        this.clock = clock;
        this.secure = secure;
    }

    // ------------------------------------------------------------------------------
    // presented: 브라우저가 내민 쪽지 값 꺼내기
    // ------------------------------------------------------------------------------
    // [하는 일] 요청에 실려 온 쿠키 중 우리 쪽지(PLANNER_REMEMBER)를 찾아 값을 돌려줘요.
    // [언제 불리나요] 로그인할 때와 요청마다 문지기들이 불러요.
    // [받는 것] request = 브라우저가 보낸 요청
    // [돌려주는 것] 쪽지 값. 없거나 모양이 이상하거나 같은 이름이 둘 이상이면 null(비어 있음)이에요.
    //
    // (문법) static 이라서 객체를 만들지 않고도 PersistentLoginService.presented(...) 로 불러요.
    public static String presented(HttpServletRequest request) {
        String value = null;
        // 요청에 실려 온 쿠키 전부예요. 쿠키가 하나도 없으면 null 이에요.
        Cookie[] cookies = request.getCookies();
        // 쿠키가 있으면 하나씩 살펴봐요. (for 는 목록을 처음부터 끝까지 하나씩 도는 반복문이에요.)
        if (cookies != null) for (Cookie cookie : cookies) {
            // 이름이 우리 쪽지가 아니면 건너뛰어요. (continue 는 이번 차례를 넘기고 다음으로 가요.)
            if (!COOKIE.equals(cookie.getName())) continue;
            // 모호한 경우는 쪽지로 인정하지 않아요. 예를 들어 같은 이름의 쪽지가 서로 다른 경로로
            // 두 개 오거나, 값이 없거나, 43글자 모양이 아니면 null 로 끝내요.
            if (value != null || cookie.getValue() == null || !TOKEN.matcher(cookie.getValue()).matches()) return null;
            value = cookie.getValue();
        }
        return value;
    }

    // 쪽지 값을 해시(되돌릴 수 없는 값)로 바꿔요. 장부에는 이 해시만 적어요.
    // 그래서 장부가 새어 나가도 그것만으로는 쪽지를 만들어 낼 수 없어요.
    // SHA-256 방식으로 계산하고 64글자의 16진수 글자로 돌려줘요. 값이 null 이면 null 이에요.
    public static String hash(String value) {
        if (value == null) return null;
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            // SHA-256 은 자바에 늘 들어 있어서 실제로는 일어나지 않아요. 그래도 문법상 받아야 해서
            // 만약을 위해 고장 신호로 바꿔 던져요.
            throw new IllegalStateException(impossible);
        }
    }

    // 해시에 맞는 장부의 줄이 지금도 쓸 수 있는지 확인해요. 쓸 수 있으면 그 줄을, 아니면 null 을 줘요.
    // "쓸 수 있다"는 기한이 안 지났고, 회원의 로그인 버전이 줄에 적힌 것과 같다는 뜻이에요.
    // (비밀번호를 바꾸면 회원의 버전이 올라가서 옛 쪽지는 이 확인에서 떨어져요.)
    public PersistentLogin valid(String hash) {
        return hash == null ? null : tokens.valid(hash, clock.instant()).orElse(null);
    }

    // 기한을 늘릴 때가 됐는지 알려 줘요. 새로 늘렸을 때의 기한(지금 + 400일)보다 1시간 이상
    // 모자라면 true예요. !isAfter는 기준 시각과 정확히 같은 때도 포함해요. 오전 9시에 발급하면 9시 59분에는
    // 아직 이르고, 10시부터 갱신 대상이에요. 자동 조회와 비밀번호 변경 요청에서는 기한을 늘리지 않아요.
    public boolean renewalDue(PersistentLogin login) {
        return !login.expiresAt().isAfter(clock.instant().plus(LIFETIME).minus(RENEW_INTERVAL));
    }

    // ------------------------------------------------------------------------------
    // replace: 이 기기의 쪽지를 새로 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 옛 쪽지는 장부에서 지우고, "로그인 유지"를 켰으면 새 쪽지를 만들어 장부에 적어요.
    // [언제 불리나요] 이메일 로그인이나 구글 로그인에 성공했을 때 SessionIssuer 가 불러요.
    // [받는 것] user = 로그인한 회원, remember = "이 기기에서 로그인 유지" 체크 여부,
    //   boundHash = 지금 세션에 묶여 있던 옛 쪽지의 해시, presentedHash = 브라우저가 내민 쪽지의 해시
    // [돌려주는 것] 새 쪽지 값. 로그인 유지를 켜지 않았으면 null 이에요.
    // [예로 따라가 보기]
    //   로그인 유지에 체크하고 로그인했고, 옛 쪽지는 없다면
    //   1) 지울 옛 쪽지가 없어서 넘어가요.  2) 새 무작위 값을 만들어요.
    //   3) 그 해시와 회원 번호, 기한(지금 + 400일)을 장부에 적어요.
    //   4) 새 쪽지 값을 돌려줘요. 브라우저에는 writeCookie 가 이 값을 쪽지로 심어요.
    //
    // @Transactional: 아래 일을 한 묶음으로 만들어요. 중간에 실패하면 장부에 한 일이 모두 없던 일이 돼요.
    @Transactional
    public String replace(User user, boolean remember, String boundHash, String presentedHash) {
        // 1단계. 세션에 묶여 있던 옛 쪽지를 장부에서 지워요.
        if (boundHash != null) tokens.revoke(boundHash);
        // 브라우저가 내민 쪽지가 위와 다른 것이면 그것도 지워요. 옛 쪽지가 남아 쓰이지 않게 하려는 거예요.
        if (presentedHash != null && !presentedHash.equals(boundHash)) tokens.revoke(presentedHash);
        // 2단계. 로그인 유지를 켜지 않았으면 새 쪽지 없이 끝내요.
        if (!remember) return null;
        // 3단계. 예측할 수 없는 무작위 32바이트를 만들고, 읽을 수 있는 글자(43글자)로 바꿔요.
        byte[] secret = new byte[32];
        random.nextBytes(secret);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        // 4단계. 장부에는 쪽지 값이 아니라 해시를 적어요. 회원 번호, 그 시점의 로그인 버전, 기한도 같이 적어요.
        tokens.save(new PersistentLogin(hash(value), user.getId(), user.getSessionVersion(), clock.instant().plus(LIFETIME)));
        return value;
    }

    // 이 쪽지를 장부에서 지워요. 로그아웃하거나 이 기기의 로그인을 끊을 때 써요.
    // 해시가 null 이면 아무것도 하지 않아요.
    @Transactional
    public void revoke(String hash) {
        if (hash != null) tokens.revoke(hash);
    }

    // 쪽지의 기한을 지금부터 400일 뒤로 늘려요. 늘렸으면 true, 못 늘렸으면 false 예요.
    // 장부 쪽 조건이 있어요. 아직 만료되지 않았고, 갱신할 때가 됐고, 회원의 로그인 버전이 같을 때만 늘어요.
    // 사용자가 화면을 쓰는 중에 LoginActivityInterceptor 가 불러요.
    @Transactional
    public boolean renew(String hash) {
        Instant now = clock.instant();
        return tokens.renew(hash, now, now.plus(LIFETIME), now.plus(LIFETIME).minus(RENEW_INTERVAL)) > 0;
    }

    // 기한이 지난 쪽지의 흔적을 장부에서 지워요. 매일 새벽 3시 23분(한국 시간)에 저절로 돌아요.
    // (cron 은 "몇 시 몇 분에 실행"을 적는 글자예요. 0 23 3 * * * 는 매일 3시 23분 0초예요.)
    // 안 지워도 만료된 줄은 어차피 쓸 수 없지만, 장부가 계속 쌓이지 않게 치우는 일이에요.
    @Scheduled(cron = "0 23 3 * * *", zone = "Asia/Seoul")
    @Transactional
    public int purgeExpired() { return tokens.purge(clock.instant()); }

    // ------------------------------------------------------------------------------
    // writeCookie: 브라우저에 쪽지 심기
    // ------------------------------------------------------------------------------
    // [하는 일] 응답에 쪽지(쿠키)를 실어 브라우저에 심어요. value 가 null 이면 쪽지를 지우라는 뜻이에요.
    // [언제 불리나요] 로그인으로 쪽지가 새로 생겼을 때, 기한을 늘렸을 때, 로그아웃해서 지울 때예요.
    // [받는 것] request = 요청, response = 응답, value = 쪽지 값(지울 때는 null)
    public void writeCookie(HttpServletRequest request, HttpServletResponse response, String value) {
        // 쪽지를 만들어요. 지울 때는 값을 빈 글자로 해요.
        Cookie cookie = new Cookie(COOKIE, value == null ? "" : value);
        // 이 쪽지는 /api 로 시작하는 주소로 요청할 때만 브라우저가 같이 보내요.
        cookie.setPath(request.getContextPath() + "/api");
        // HttpOnly: 화면의 자바스크립트가 이 쪽지를 읽지 못하게 해요. 남이 심은 코드가 훔쳐 가는 일을 막아요.
        cookie.setHttpOnly(true);
        // Secure: HTTPS(암호화된 연결)에서만 보내요. 설정이 켜져 있거나 이번 요청이 HTTPS 면 켜요.
        cookie.setSecure(secure || request.isSecure());
        // SameSite=Lax: 다른 사이트에서 몰래 보낸 요청에는 이 쪽지를 같이 보내지 않게 해요.
        cookie.setAttribute("SameSite", "Lax");
        // 쪽지의 수명(초)이에요. 심을 때는 400일, 지울 때는 0초라서 브라우저가 바로 버려요.
        // toIntExact 는 큰 숫자를 int 로 바꾸되, 넘치면 오류를 내는 자바 기본 도구예요.
        cookie.setMaxAge(value == null ? 0 : Math.toIntExact(LIFETIME.toSeconds()));
        // 응답에 쪽지를 실어요. 브라우저가 이것을 받아 보관해요.
        response.addCookie(cookie);
    }
}
