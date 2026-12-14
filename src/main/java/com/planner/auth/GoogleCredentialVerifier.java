// ====================================================================================
// 이 파일 한눈에 보기: GoogleCredentialVerifier.java
// ====================================================================================
// [한마디로]
// 구글이 보내 준 "이 사람은 이 구글 계정이 맞아요"라는 증명서(ID 토큰)가 진짜인지 확인하는 파일이에요.
// 식당으로 치면 손님이 내민 신분증이 위조가 아닌지, 기한이 지나지 않았는지, 우리 가게에 보낸 것이
// 맞는지 입구에서 꼼꼼히 살펴보는 직원이에요.
//
// [왜 필요한가요]
// 화면(브라우저)이 보내는 값은 누구나 흉내 낼 수 있어요. 이 확인이 없으면 남이 만든 가짜 증명서로
// 다른 사람의 계정에 들어올 수 있어요. 그래서 구글이 서명한 진짜 증명서만 통과시켜요.
//
// [사이트에서 언제 실행되나요]
// 로그인 화면이나 설정 화면에서 구글 계정을 고르면, 화면이 증명서를 서버에 보내요.
// 그때 GoogleAuthController 의 login 과 link 가 이 파일의 verify 를 불러요.
//
// [앞뒤로 이어지는 파일]
// GoogleAuthController → 이 파일 → GoogleLoginConfig(우리 서비스의 구글 클라이언트 ID),
// SignupValidator 의 looksLikeEmail
// 통과한 결과는 VerifiedGoogleIdentity 에 담겨 나가고, GoogleAccountService 가 받아서 써요.
//
// [이 파일에 나오는 낯선 말]
// - ID 토큰(credential): 구글이 "이 사람은 이 계정이에요"라고 서명해서 만들어 준 증명서 글자예요.
//   이 파일에서는 JWT 라고도 불러요.
// - 서명: 증명서가 위조되지 않았음을 구글의 공개 열쇠로 확인하는 장치예요.
// - 공개 열쇠(JWKS): 구글이 인터넷에 공개해 둔, 서명을 확인하는 열쇠 목록이에요.
// - 클라이언트 ID: 구글에 등록해 둔 우리 서비스의 이름표예요. 비밀 값은 아니에요.
// - nonce: 한 번만 쓰는 무작위 값이에요. 예전에 쓴 증명서를 다시 내미는 것을 막아요.
// - 401: 로그인이 필요해요. 503: 지금은 처리할 수 없어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 로그인과 가입, 구글 로그인 같은 "누구인지
// 확인하는 일"을 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock, Duration, Instant, Date: 지금 시각과 시간의 길이, 어느 한순간 (자바 기본 도구)
// - ResponseStatusException: 응답 번호와 문장을 실어 던지는 스프링의 예외
// - com.nimbusds 로 시작하는 것들: 증명서(JWT)를 읽고 서명을 확인해 주는 외부 도구 모음이에요.
//   JWKSource 는 구글의 공개 열쇠를 가져와 보관해 주는 도구예요.
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jwt.proc.BadJWTException;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;

// @Component: "이 클래스의 객체를 스프링이 하나 만들어서 보관해 달라"는 이름표예요.
// 필요한 곳(GoogleAuthController)에는 스프링이 그것을 넣어 줘요.
@Component
public class GoogleCredentialVerifier {
    // 구글이 공개 열쇠 목록을 올려 둔 주소예요. 코드에 고정해 두었어요.
    // 설정으로 바꿀 수 없게 해서 엉뚱한 곳에서 열쇠를 가져오는 일을 막아요.
    private static final String JWKS = "https://www.googleapis.com/oauth2/v3/certs";
    // 증명서 글자의 최대 길이예요. 이보다 길면 읽어 보지도 않고 거절해요.
    // 터무니없이 큰 값을 보내 서버를 괴롭히는 일을 막아요.
    static final int MAX_LENGTH = 16_384;
    // 우리 서비스의 구글 클라이언트 ID 설정이에요. 켜져 있는지, 어떤 ID 인지 여기서 알아요.
    private final GoogleLoginConfig config;
    // 지금 시각을 알려 주는 시계예요. 증명서의 기한을 볼 때 써요.
    private final Clock clock;
    // 증명서의 서명과 내용을 차례로 확인하는 외부 도구예요. 생성자에서 열쇠 고르는 방법을 정해 줘요.
    private final DefaultJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();

    // 스프링이 부르는 진짜 생성자예요. 구글의 공개 열쇠를 인터넷에서 가져오는 도구를 만들어
    // 아래 생성자에 넘겨요. (@Autowired: 스프링이 이 생성자를 쓰라는 표시예요.)
    // 열쇠는 처음 확인이 필요할 때 가져와요. 서버가 켜질 때는 가져오지 않아요(lazy).
    @Autowired
    public GoogleCredentialVerifier(GoogleLoginConfig config, Clock clock) throws IOException {
        // 열쇠 가져오는 방법을 정해요.
        // - 연결 2초, 읽기 3초, 받는 크기 최대 64KB(65536)로 제한해서 구글이 느리거나 이상한 값을
        //   줘도 오래 매이지 않게 해요.
        // - 다른 주소로 안내(리다이렉트)하는 응답은 따라가지 않게 해서 엉뚱한 곳으로 새지 않게 해요.
        this(config, clock, JWKSourceBuilder.<SecurityContext>create(URI.create(JWKS).toURL(),
                new DefaultResourceRetriever(2000, 3000, 65536) {
                    @Override protected HttpURLConnection openHTTPConnection(URL url) throws IOException {
                        HttpURLConnection connection = super.openHTTPConnection(url);
                        connection.setInstanceFollowRedirects(false);
                        return connection;
                    }
                // 가져온 열쇠를 1시간 동안 기억해 두고(캐시), 기억이 끝나기 전에 미리 새로 받아 오지는
                // 않아요. 또 열쇠 요청은 30초에 한 번까지만 보내도록 제한해요. 구글을 너무 자주
                // 부르지 않으려는 거예요.
                }).cache(Duration.ofHours(1).toMillis(), 3500).refreshAheadCache(false)
                .rateLimited(Duration.ofSeconds(30).toMillis()).build()); // lazy: no fetch until verification
    }

    // 테스트용 생성자예요. 같은 패키지(폴더) 안에서만 쓸 수 있어요.
    // 인터넷에서 열쇠를 가져오는 대신, 테스트가 직접 만든 열쇠를 끼워 넣을 수 있게 열어 둔
    // 틈이에요. 그래서 인터넷 없이도 확인 과정을 점검할 수 있어요. 실제 설정을 바꾸려는 용도는 아니에요.
    GoogleCredentialVerifier(GoogleLoginConfig config, Clock clock, JWKSource<SecurityContext> trustedKeys) {
        this.config = config;
        this.clock = clock;
        // 서명 방식은 RS256 만 받아요. 다른 방식으로 서명된 증명서는 통과하지 못해요.
        processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, trustedKeys));
        // 서명이 맞으면 이어서 증명서 안의 내용을 아래 validate 로 확인하게 해요.
        processor.setJWTClaimsSetVerifier((claims, ignored) -> validate(claims));
    }

    // ------------------------------------------------------------------------------
    // verify: 증명서 확인
    // ------------------------------------------------------------------------------
    // [하는 일] 구글 증명서의 서명과 내용을 모두 확인하고, 통과하면 그 안의 정보를 돌려줘요.
    // [언제 불리나요] 화면이 구글 증명서를 보내 구글 로그인이나 계정 연결을 시도할 때예요.
    // [받는 것] credential = 증명서 글자
    // [돌려주는 것] 통과하면 구글 고유 번호(subject), 확인된 이메일, nonce 를 담은
    //   VerifiedGoogleIdentity. 안 되면 예외를 던져요. 구글 열쇠를 못 가져오면 503,
    //   그 밖에는 401 과 "Google 인증 정보를 확인할 수 없습니다. 다시 시도해 주세요." 예요.
    // [예로 따라가 보기]
    //   위조된 증명서가 왔다면
    //   1) 길이와 모양을 봐요. 읽을 수는 있어요.
    //   2) 구글 열쇠로 서명을 확인해요. 맞지 않아서 예외가 나요.
    //   3) 그 예외를 401 로 바꿔 던져요. 호출한 쪽은 로그인을 거절해요.
    public VerifiedGoogleIdentity verify(String credential) {
        // 1단계. 구글 로그인이 꺼져 있거나, 증명서가 비었거나, 너무 길면 바로 거절해요.
        // (문법) || 는 "또는"이에요. 하나라도 맞으면 전체가 맞아요.
        if (!config.enabled() || credential == null || credential.isBlank() || credential.length() > MAX_LENGTH) throw invalid();
        try {
            // 2단계. 증명서 글자를 읽어서 구조(머리, 내용, 서명)로 나눠요. 읽을 수 없으면 예외가 나요.
            SignedJWT jwt = SignedJWT.parse(credential);
            // 3단계. 서명 방식이 RS256 이고 열쇠 이름표(KeyID)가 적혀 있는지 봐요.
            // 아니면 어느 열쇠로 확인할지 알 수 없어서 거절해요.
            if (!JWSAlgorithm.RS256.equals(jwt.getHeader().getAlgorithm()) || jwt.getHeader().getKeyID() == null
                    || jwt.getHeader().getKeyID().isBlank()) throw invalid();
            // 4단계. 구글 열쇠로 서명을 확인하고, 이어서 내용을 validate 로 확인해요.
            // 둘 중 하나라도 어긋나면 이 줄에서 예외가 나요.
            JWTClaimsSet claims = processor.process(jwt, null);
            // 5단계. 모두 통과했어요. 구글 고유 번호, 이메일, nonce 를 꺼내 돌려줘요.
            return new VerifiedGoogleIdentity(claims.getSubject(), claims.getStringClaim("email"), claims.getStringClaim("nonce"));
        } catch (KeySourceException unavailable) {
            // 구글의 열쇠 목록을 가져오지 못했어요. 증명서가 틀린 것이 아니라 지금 확인을 못 하는 거예요.
            // 그래서 401 이 아니라 503(지금은 처리할 수 없어요)으로 알려요.
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google 인증을 잠시 사용할 수 없습니다.");
        } catch (ParseException | BadJOSEException | JOSEException | IllegalArgumentException invalidToken) {
            // 증명서를 읽다 난 오류에는 받은 증명서 내용이 섞여 있을 수 있어요.
            // 그래서 이 오류를 로그에 남기거나 다른 예외에 이어 붙이거나 밖으로 보내지 않아요.
            // 증명서를 어디에도 흘리지 않으려는 거예요. 그냥 새 401 만 던져요.
            throw invalid();
        }
    }

    // ------------------------------------------------------------------------------
    // validate: 증명서 안의 내용 확인
    // ------------------------------------------------------------------------------
    // [하는 일] 서명이 맞은 증명서의 내용이 우리가 기대하는 것과 모두 맞는지 봐요.
    // [언제 불리나요] verify 안에서 서명 확인 직후에 자동으로 불려요. (생성자에서 연결해 뒀어요.)
    // [받는 것] claims = 증명서에 적힌 내용 묶음
    // [돌려주는 것] 없어요. 하나라도 어긋나면 BadJWTException 을 던져서 verify 가 거절하게 해요.
    // 확인하는 것은 다음과 같아요.
    // - 발급자가 구글인지
    // - 받는 사람(aud)이 우리 클라이언트 ID 하나뿐인지
    // - 발급 시각과 만료 시각이 이치에 맞고 지금이 그 사이인지(시계 오차 60초, 발급은 1시간 이내)
    // - 구글 고유 번호가 정해진 모양인지
    // - 구글이 이메일을 확인했다고 적혀 있는지(email_verified)
    // - 이메일이 100자 이하이고 이메일 모양인지
    // - nonce 가 43글자인지(이 서버가 만들어 주는 nonce 의 길이예요)
    private void validate(JWTClaimsSet claims) throws BadJWTException {
        // 증명서에서 확인에 필요한 값들을 먼저 꺼내 둬요.
        // issuer: 발급자, aud: 증명서를 받을 사람(audience), azp: 증명서를 요청한 쪽 이름표
        String issuer = claims.getIssuer();
        List<String> aud = claims.getAudience();
        Object azp = claims.getClaim("azp");
        Instant now = clock.instant();
        // 발급 시각, 만료 시각, "이 시각 전에는 쓸 수 없음" 시각이에요.
        Date issued = claims.getIssueTime(), expires = claims.getExpirationTime(), notBefore = claims.getNotBeforeTime();
        String subject = claims.getSubject();
        // 아래 조건 중 하나라도 맞으면 가짜이거나 잘못된 증명서예요. 한 줄씩 풀어 읽으면 이래요.
        // (문법) ! 는 "아니면", && 는 "그리고", || 는 "또는"이에요.
        // 1) 발급자가 accounts.google.com 이 아니에요.
        // 2) 받는 사람이 없거나 우리 클라이언트 ID 하나가 아니에요.
        // 3) azp 가 있는데 우리 클라이언트 ID 가 아니에요.
        // 4) 발급·만료 시각이 없거나, 만료가 발급보다 이르거나, 이미 만료됐어요.
        // 5) 발급이 지금보다 60초 넘게 미래이거나, 1시간보다 오래전이에요.
        // 6) "이 시각 전에는 쓸 수 없음"이 지금보다 60초 넘게 미래예요.
        // 7) 고유 번호가 없거나 보이는 영어 글자·숫자·기호 1~255자 모양이 아니에요.
        // 8) 구글이 이메일을 확인했다는 표시(email_verified)가 참이 아니에요.
        // 9) 이메일이 글자가 아니거나 100자를 넘거나 이메일 모양이 아니에요.
        // 10) nonce 가 글자가 아니거나 43글자가 아니에요.
        // (문법) instanceof String email 은 "글자이면 그것을 email 이라는 이름으로 쓰겠다"는 뜻이에요.
        if (!("accounts.google.com".equals(issuer) || "https://accounts.google.com".equals(issuer))
                // 1) 발급자 확인.
                || aud == null || !aud.equals(List.of(config.clientId()))
                || (azp != null && !config.clientId().equals(azp))
                // 3)~4) azp 확인 다음, 발급·만료 시각 확인.
                || issued == null || expires == null || !expires.after(issued) || !expires.toInstant().isAfter(now)
                || issued.toInstant().isAfter(now.plusSeconds(60)) || issued.toInstant().isBefore(now.minusSeconds(3600))
                || (notBefore != null && notBefore.toInstant().isAfter(now.plusSeconds(60)))
                // 5)~6) 위에서 시각 확인이 이어져요. 7) 고유 번호 확인.
                || subject == null || !subject.matches("[\\x21-\\x7e]{1,255}")
                || !Boolean.TRUE.equals(claims.getClaim("email_verified"))
                // 8) 이메일 확인 표시, 9) 이메일 모양, 10) nonce 길이 확인.
                || !(claims.getClaim("email") instanceof String email) || email.length() > 100 || !SignupValidator.looksLikeEmail(email)
                || !(claims.getClaim("nonce") instanceof String nonce) || nonce.length() != 43) {
            // 하나라도 어긋났어요. 무엇이 어긋났는지는 밖에 알리지 않고 같은 예외로 거절해요.
            throw new BadJWTException("Invalid Google ID token");
        }
    }

    // 401(로그인이 필요해요) 응답용 예외를 만들어 줘요. 문장은 늘 같아요.
    // 이유를 자세히 알리지 않는 것은 공격하는 사람에게 단서를 주지 않으려는 거예요.
    // GoogleAuthController 와 GoogleNonceStore 도 이 메서드를 가져다 써요.
    static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google 인증 정보를 확인할 수 없습니다. 다시 시도해 주세요.");
    }
}
