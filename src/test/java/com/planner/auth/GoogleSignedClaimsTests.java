// ====================================================================================
// 이 파일 한눈에 보기: GoogleSignedClaimsTests.java
// ====================================================================================
// [한마디로]
// "Google 로 로그인"을 눌렀을 때 브라우저가 서버에 내미는 신분증(Google 이 서명해 준 글자 묶음)을
// 서버가 제대로 가려내는지 확인하는 테스트예요. 식당으로 치면, 입구 직원이 손님의 신분증에서
// 발급처, 유효기간, 이름 같은 칸을 하나씩 확인하는 일을 가짜 신분증으로 연습해 보는 거예요.
//
// [왜 필요한가요]
// 이 확인이 허술하면 남의 신분증이나 기간이 지난 신분증으로도 로그인될 수 있어요.
// 그래서 칸 하나가 틀릴 때마다 서버가 거절하는지 칸별로 따로 점검해 둬요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 믿는 열쇠로 서명했고 모든 칸이 맞는 신분증이면, 회원 식별 값(subject)과 일회용 확인 값(nonce)을
//   그대로 꺼내 줘요.
// - 서명이 진짜여도 칸 하나가 틀리면 401(로그인이 필요해요) 로 거절해요. 점검하는 칸은 발급처,
//   받는 곳, 받는 곳이 둘 이상인 경우, 요청한 곳(azp), 만료, 미래에 발급, 아직 쓸 수 없음,
//   이메일 미확인, 확인 값(nonce) 없음, 모두 아홉 가지예요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(검사기에 신분증을 내밂) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → auth 폴더의 GoogleCredentialVerifier(신분증 검사기) → 같은 폴더의 GoogleLoginConfig
// (우리 사이트의 Google 클라이언트 ID). 스프링을 켜지 않고 이 검사기만 따로 써 봐요.
//
// [이 파일에 나오는 낯선 말]
// - 신분증(credential): Google 이 "이 사람이 맞다"고 서명해서 브라우저에 준 글자 묶음이에요.
//   JWT 라는 양식이고, 안의 한 칸 한 칸을 클레임(claim)이라고 불러요.
// - 서명과 열쇠: 신분증 끝에 붙는 위조 방지 도장이에요. 도장을 찍은 개인 열쇠와 짝이 되는
//   공개 열쇠로 진짜인지 확인해요. 실제로는 Google 이 공개한 열쇠를 쓰고, 이 테스트는 임시로
//   만든 열쇠를 써요.
// - subject(sub): 신분증 주인을 가리키는 Google 쪽 번호예요. 이메일이 바뀌어도 그대로예요.
// - nonce: 로그인 한 번마다 서버가 따로 내주는 일회용 값이에요. 지난 신분증을 다시 내미는
//   일을 막으려고 신분증 안에도 같은 값이 들어 있어야 해요.
// - 401: 로그인이 필요하다(신원을 확인할 수 없다)는 뜻의 상태 코드예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입과 로그인에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock, Instant, ZoneOffset: 시각을 다루는 자바 기본 도구. Clock.fixed 는 멈춰 있는 시계예요.
// - com.nimbusds...: 신분증(JWT)을 만들고 서명하고 열쇠를 만드는 외부 도구 (RSA 는 열쇠 종류 이름)
// - ParameterizedTest, MethodSource: 같은 테스트를 값만 바꿔 여러 번 돌려 주는 JUnit 도구
// - ResponseStatusException: "이 상태 코드로 답하라"는 정보가 담긴 예외
// - assertThat, assertThatThrownBy: "결과가 이래야 한다", "이 예외가 나야 한다"고 확인하는 도구
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 이 테스트는 임시로 만든 열쇠와 멈춰 있는 시계만 써요. Google 서버에 접속하거나 진짜 계정 정보를
// 쓰는 일은 절대 없어요.
//
// 이 클래스에는 @SpringBootTest 같은 이름표가 없어요. 스프링을 켜지 않고 검사기 객체 하나만
// 직접 만들어서 쓰는 가벼운 테스트라서, 빨리 끝나요.
class GoogleSignedClaimsTests {
    // 테스트 안의 "지금 시각"이에요. 시계를 이 시각에 멈춰 두면 만료나 미래 발급 같은 시간 규칙이
    // 언제 돌려도 똑같이 확인돼요. (문법) static final 은 "하나만 만들고 바꿀 수 없다"예요.
    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    // 우리 사이트의 Google 클라이언트 ID 로 쓰는 가짜 값이에요. 신분증의 "받는 곳" 칸과 맞아야 해요.
    private static final String ID = "123456789012-localtest.apps.googleusercontent.com";
    // 일회용 확인 값(nonce)의 가짜예요. 글자 "n" 43개예요. 검사기는 nonce 가 43글자인지 봐요.
    private static final String NONCE = "n".repeat(43);
    // 이 테스트가 신분증에 서명할 때 쓰는 임시 열쇠예요. 모든 테스트가 함께 써요.
    private static RSAKey key;
    // 검사 대상이에요. 아래 init 에서 한 번 만들어요.
    private static GoogleCredentialVerifier verifier;

    // @BeforeAll: 이 클래스의 테스트들을 돌리기 전에 딱 한 번 먼저 실행하는 준비 메서드예요.
    @BeforeAll static void init() throws Exception {
        // 임시 열쇠 한 쌍을 새로 만들어요. 2048 은 열쇠의 크기(보안 강도)이고, "test-key" 는 열쇠 이름표예요.
        key = new RSAKeyGenerator(2048).keyID("test-key").generate();
        // 열쇠 상자 안에는 공개 열쇠만 넣어요. 서명하는 개인 열쇠는 검사기가 가질 필요가 없어요.
        JWKSet keys = new JWKSet(key.toPublicJWK());
        // 검사기를 만들어요. 세 번째 값은 "믿는 공개 열쇠를 어디서 가져올지"인데, 운영에서는
        // Google 이 공개한 열쇠 목록을 인터넷에서 받아 오고, 여기서는 방금 만든 열쇠 상자를 그대로 내줘요.
        // 시계는 NOW 에 멈춘 시계를 넣어요. 이 세 값을 받는 생성자는 테스트가 쓰라고 열어 둔 것이에요.
        // (문법) (selector, context) -> ... 는 람다예요. 이름 없이 짧게 쓴 메서드예요.
        verifier = new GoogleCredentialVerifier(new GoogleLoginConfig(ID), Clock.fixed(NOW, ZoneOffset.UTC),
                (selector, context) -> selector.select(keys));
    }

    // 테스트용 신분증을 한 장 만들어서 글자로 돌려주는 도우미예요. 테스트가 아니에요.
    // 기본값은 "모든 칸이 맞는 정상 신분증"이고, 받은 change 가 그중 칸 몇 개를 망가뜨려요.
    // (문법) Consumer<...> 는 "무언가를 받아서 고치기만 하는 일"을 담는 그릇이에요.
    private String fixture(Consumer<JWTClaimsSet.Builder> change) throws Exception {
        // 정상 신분증의 칸을 채워요. (문법) var 는 "오른쪽 값을 보고 종류를 자바가 알아서 정하라"예요.
        // - issuer: 발급처 (Google)  - subject: 주인 번호  - audience: 받는 곳 (우리 사이트의 ID)
        // - azp: 이 신분증을 요청한 곳 (이것도 우리 사이트의 ID)
        // - issueTime: 발급 시각 (지금보다 2초 전)  - expirationTime: 만료 시각 (지금부터 3500초 뒤)
        // - email_verified: Google 이 이메일을 확인했는지  - email: 이메일  - nonce: 일회용 확인 값
        var claims = new JWTClaimsSet.Builder().issuer("https://accounts.google.com").subject("119900000000000000001")
                .audience(ID).claim("azp", ID).issueTime(Date.from(NOW.minusSeconds(2)))
                .expirationTime(Date.from(NOW.plusSeconds(3500))).claim("email_verified", true)
                .claim("email", "planner.qa@gmail.com").claim("nonce", NONCE);
        // 호출한 쪽이 넘긴 일을 실행해서, 정상 신분증의 칸 일부를 일부러 망가뜨려요.
        // 정상 신분증을 원하면 아무것도 안 하는 일(claims -> {})을 넘겨요.
        change.accept(claims);
        // 머리말에 "RS256 방식으로 서명했고, 열쇠 이름은 test-key"라고 적고 칸들을 붙여서 신분증을 만들어요.
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims.build());
        // 개인 열쇠로 서명 도장을 찍어요. 이 도장이 진짜 열쇠로 찍혔는지를 검사기가 공개 열쇠로 확인해요.
        jwt.sign(new RSASSASigner(key));
        // 신분증을 한 줄 글자로 바꿔서 돌려줘요. 브라우저가 서버에 보내는 모양과 같아요.
        return jwt.serialize();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 믿는 열쇠로 서명했고 모든 칸이 맞으면 신분증을 받아 준다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 정상 신분증을 내밀면 검사기가 거절하지 않고, 주인 번호(subject)와 일회용 확인
    //   값(nonce)을 신분증에 적힌 그대로 돌려줘요.
    // [왜 이 테스트가 있나요] 거절 테스트만 있으면 "무조건 다 거절하는 고장난 검사기"도 통과해요.
    //   정상 신분증은 받아 준다는 반대쪽 약속을 함께 지켜야 해요.
    // [따라가 보기]
    //   1) 아무것도 망가뜨리지 않은 신분증을 만들어요. 2) 검사기에 내밀어요.
    //   3) 돌려받은 주인 번호와 nonce 가 신분증에 넣은 값과 같은지 봐요.
    @Test void acceptsOnlyVerifiedIdentityFromTheTrustedKey() throws Exception {
        // 준비와 실행. 정상 신분증을 만들어 검사기에 내밀어요. 거절하면 여기서 예외가 나서 실패해요.
        var verified = verifier.verify(fixture(claims -> {}));
        // 확인. 돌려받은 상자의 주인 번호와 nonce 가 넣어 둔 값과 같아야 해요.
        assertThat(verified.subject()).isEqualTo("119900000000000000001");
        assertThat(verified.nonce()).isEqualTo(NONCE);
    }

    // 아래 테스트에 넘길 "망가뜨릴 칸" 목록이에요. 한 줄이 테스트 한 번이 돼요.
    // 각 줄은 (사람이 읽는 이름, 정상 신분증의 어느 칸을 어떻게 고칠지)예요.
    // - issuer: 발급처를 Google 이 아닌 곳으로 바꿔요.
    // - audience: 받는 곳을 우리 사이트가 아닌 곳으로 바꿔요.
    // - multiple audiences: 받는 곳을 우리 사이트와 다른 곳, 두 군데로 해요.
    // - authorized party: 신분증을 요청한 곳(azp)을 다른 곳으로 바꿔요.
    // - expired: 만료 시각을 "지금"으로 해서 이미 끝난 것으로 만들어요.
    // - future issue: 발급 시각을 지금보다 180초 뒤로 해요. 아직 발급되지 않은 신분증이에요.
    // - not active yet: "이 시각 전에는 쓸 수 없음" 칸을 지금보다 180초 뒤로 해요.
    // - email not verified: Google 이 이메일을 확인하지 않았다고 해요.
    // - no nonce: 일회용 확인 값 칸을 없애요.
    static Stream<Arguments> rejected() {
        return Stream.of(arg("issuer", b -> b.issuer("https://example.invalid")),
                arg("audience", b -> b.audience("other")), arg("multiple audiences", b -> b.audience(List.of(ID,"other"))),
                // 위 세 줄은 발급처와 받는 곳, 아래는 요청한 곳(azp)과 만료예요.
                arg("authorized party", b -> b.claim("azp","other")), arg("expired", b -> b.expirationTime(Date.from(NOW))),
                // 아래 두 줄은 시간에 관한 것으로, 발급 시각과 "이 시각 전에는 쓸 수 없음" 칸을 미래로 해요.
                arg("future issue", b -> b.issueTime(Date.from(NOW.plusSeconds(180)))),
                arg("not active yet", b -> b.notBeforeTime(Date.from(NOW.plusSeconds(180)))),
                // 마지막 줄은 이메일 미확인과 nonce 없음이에요.
                arg("email not verified", b -> b.claim("email_verified",false)), arg("no nonce", b -> b.claim("nonce",null)));
    }

    // 이름과 고치는 일을 한 쌍으로 묶는 짧은 도우미예요. 위 목록이 읽기 쉽도록 만들어 뒀어요.
    static Arguments arg(String label, Consumer<JWTClaimsSet.Builder> change) { return Arguments.of(label, change); }

    // ------------------------------------------------------------------------------
    // 테스트: 서명이 진짜여도 칸 하나가 틀리면 거절한다 (아홉 가지를 하나씩)
    // ------------------------------------------------------------------------------
    // [지키는 약속] 위 목록의 아홉 경우마다, 신분증에 진짜 서명이 있어도 검사기는 401 로 거절해요.
    // [왜 이 테스트가 있나요] 서명만 확인하고 칸을 안 보면, 도장은 진짜인데 기간이 지났거나 다른
    //   사이트용으로 발급된 신분증으로도 로그인되는 구멍이 생겨요. 칸마다 따로 막혀 있는지 점검해요.
    // [따라가 보기]
    //   1) 목록의 한 줄을 받아 정상 신분증의 해당 칸만 망가뜨리고 서명해요.
    //   2) 검사기에 내밀어요. 3) 401 과 함께 ResponseStatusException 이 나오는지 봐요.
    //   4) 목록의 아홉 줄에 대해 이 과정이 각각 한 번씩 돌아요.
    //
    // @ParameterizedTest(name="reject: {0}"): 같은 테스트를 값만 바꿔 여러 번 돌려 달라는 이름표예요.
    // name 은 화면에 보일 이름이라, 첫 번째 값(label)이 {0} 자리에 들어가서 "reject: expired" 처럼 나와요.
    // @MethodSource("rejected"): 돌릴 값 목록을 위의 rejected 메서드에서 가져오라는 이름표예요.
    @ParameterizedTest(name="reject: {0}") @MethodSource("rejected")
    void rejectsInvalidClaimsEvenWhenSigned(String label, Consumer<JWTClaimsSet.Builder> change) throws Exception {
        // 준비. 목록에서 받은 "칸 고치기"를 적용해 서명까지 마친 신분증을 만들어요.
        String fixture = fixture(change);
        // 실행과 확인. 검사기가 거절하며 예외를 던져야 하고, 그 예외의 상태 코드가 401 이어야 해요.
        // (문법) isInstanceOfSatisfying 은 "이 종류의 예외인지 보고, 맞으면 안의 확인을 이어서 한다"예요.
        assertThatThrownBy(() -> verifier.verify(fixture)).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode().value()).isEqualTo(401));
    }
}
