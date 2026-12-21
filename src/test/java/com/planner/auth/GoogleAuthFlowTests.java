// ====================================================================================
// 이 파일 한눈에 보기: GoogleAuthFlowTests.java
// ====================================================================================
// [한마디로]
// "Google 로그인" 기능이 약속대로 움직이는지 자동으로 확인하는 테스트 모음이에요.
// 식당으로 치면, 문을 열기 전에 가짜 손님을 보내서 "구글 신분증으로 입장하기" 창구가
// 제대로 일하는지 미리 점검하는 것과 같아요.
//
// [왜 필요한가요]
// 이 창구는 신분증을 잘못 받아 주면 남의 계정으로 들어가는 사고가 나요. 사람이 매번 눌러
// 보기 어려운 위험한 경우(남의 신분증, 만료된 번호, 두 번 쓴 번호 등)를 이 테스트가 대신 확인해요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 설정 주소는 로그인 상태를 만들지 않고, 로그인하지 않은 사람은 나머지 주소에서 막혀요.
// - 바꾸는 요청(nonce, login, signup, confirm, link, pair, unpair, choose)은 확인 표시(머리글)가 없으면 403 으로 막혀요.
// - 새 Google 계정은 같은 세션에서 가입을 선택한 뒤에만 회원이 돼요.
// - 일회용 번호(nonce)는 만든 세션에서만, 한 번만, 5분 안에, 정해진 용도로만 통해요.
// - 같은 이메일의 기존 회원은 비밀번호를 확인하거나 로그인 후 설정에서 연결할 수 있어요.
//   연결 전의 회원 번호와 개인 일정, 팀이 새 Google 로그인에서도 유지돼요.
// - 이미 로그인한 상태에서는 다른 구글 계정으로 바뀌지 않아요(409).
// - 믿을 수 없는 서명의 신분증은 회원도, 로그인도, 기억 쪽지도 남기지 않아요.
//
// [사이트에서 언제 실행되나요]
// 사이트에서는 실행되지 않고 테스트에서만 돌아요. 확인하는 서버 코드는 로그인 화면(LoginForm)과
// 설정 화면(SettingsPage)의 "Google" 버튼이 부르는 /api/auth/google 아래 주소들이에요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → GoogleAuthController(주소 받는 창구), GoogleNonceStore(일회용 번호 보관),
// GoogleCredentialVerifier(신분증 검사), GoogleAccountService(회원 만들기와 연결),
// TestAccounts(가입하고 로그인한 사람 만드는 도우미)
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [이 파일에 나오는 낯선 말]
// - 구글 신분증(credential): 구글이 "이 사람은 이 이메일 주인이에요"라고 서명해서 준 긴 글자예요.
// - nonce(일회용 번호): 서버가 로그인 한 번마다 새로 만들어 주는 한 번만 쓰는 번호예요.
//   신분증 안에 이 번호가 들어 있어야 통과해요. 옛날 신분증을 다시 쓰는 것을 막아요.
// - 서명과 키: 신분증이 진짜인지 확인하는 도장과 도장 확인용 열쇠예요.
// - 연결(link): 이미 가입한 플래너 계정에 구글 계정을 붙이는 일이에요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 로그인과 가입에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - static 으로 시작하는 줄: 이름 앞부분 없이 get(...), post(...), status() 처럼 바로 쓰게 해 줘요.
//   get 과 post 는 가짜 요청을 만들고, status 와 jsonPath 는 응답을 확인해요.
// - assertThat, assertThatThrownBy: "결과가 이래야 한다", "이 일은 예외가 나야 한다"를 확인하는 도구
// - Clock, Instant, Duration: 시각, 한 순간, 시간의 길이를 다루는 자바 기본 도구
// - ParameterizedTest, ValueSource: 같은 테스트를 값만 바꿔 여러 번 돌리게 하는 도구
// - MockHttpSession, MockMvc: 가짜 세션(번호표 보관함)과 가짜 요청 도구
// - JsonPath: 응답 JSON 글자에서 값을 꺼내는 도구
// - com.nimbusds 로 시작하는 것들: 테스트용 신분증을 직접 만들고 서명하는 도구
// - TestAccounts, UserRepository: 가입한 사람 만들기 도우미와 회원 장부 담당(DB 에서 꺼내고 적는 곳)
import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.HttpHeaders;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.planner.config.TimeConfig;
import com.planner.notification.ReminderMailer;
import com.planner.support.TestAccounts;
import com.planner.user.UserRepository;

import jakarta.servlet.http.Cookie;

// 이 클래스의 테스트는 임시 DB(H2), 지어낸 ID, 메모리 안에서 만든 테스트 전용 키만 써요.
// 진짜 Google 로그인도, 바깥에서 키를 가져오는 일도 필요하지 않아요.
//
// @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// properties 는 이 테스트에서만 덮어쓰는 설정이에요. server.servlet.session.cookie.secure=true 는
// 세션 쪽지(쿠키)를 보안 연결에서만 쓰게 하라는 설정이에요. 실제 서버와 같은 조건으로 확인해요.
@SpringBootTest(properties = "server.servlet.session.cookie.secure=true")
// @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
@AutoConfigureMockMvc
// @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
@AutoConfigureTestDatabase
// Google 로그인 흐름 전체(번호 받기, 로그인, 연결)를 가짜 요청으로 점검하는 테스트 클래스예요.
class GoogleAuthFlowTests {
    // 아래 상수들은 테스트 전체에서 같은 글자를 되풀이해 쓰려고 이름을 붙여 둔 거예요.
    // (문법) private static final 은 "이 클래스 안에서만 쓰고, 한 번 정하면 바꿀 수 없다"예요.
    // CLIENT: 테스트용으로 지어낸 구글 앱 번호예요. 신분증이 "이 사이트용"인지 확인할 때 써요.
    private static final String CLIENT = "123456789-test.apps.googleusercontent.com";
    // BASE: Google 로그인 주소들의 공통 앞부분이에요. 뒤에 config, nonce, login 같은 글자를 붙여요.
    private static final String BASE = "/api/auth/google/";
    // ME: "지금 로그인한 사람이 누구예요?"를 묻는 주소예요. 로그인 여부를 확인할 때 써요.
    private static final String ME = "/api/auth/me";
    // COOKIE: 서버가 "이 기기에서 로그인 유지"를 위해 브라우저에 건네는 쪽지의 이름이에요.
    private static final String COOKIE = "PLANNER_REMEMBER";
    private static final String PAGE_USER = "X-Planner-User";

    // 테스트 안에서만 쓰는 도구들을 스프링에 등록하는 클래스예요.
    // @TestConfiguration: "테스트용 설정"이라는 이름표예요. proxyBeanMethods = false 는
    // 설정 내부 호출을 가볍게 처리하라는 옵션이에요. 지금은 이렇게 적는다고만 알아 두면 돼요.
    // 이 클래스가 시계, 열쇠, 신분증 검사기를 가짜로 바꿔치기해서 인터넷 없이 시험할 수 있어요.
    @TestConfiguration(proxyBeanMethods = false)
    // static class TestTime: 다른 클래스 안에 들어 있는 작은 클래스예요.
    static class TestTime {
        // now: 테스트 안의 "지금 시각"이에요. 2030년 1월 1일로 고정해 두고, 필요할 때만 앞으로 돌려요.
        private Instant now = Instant.parse("2030-01-01T00:00:00Z");
        // trusted: 서버가 믿는 열쇠 한 쌍이에요. 이 열쇠로 서명한 신분증만 진짜로 받아들여요.
        private final RSAKey trusted;
        // unrelated: 서버가 믿지 않는 다른 열쇠예요. 이름표(keyID)는 같지만 열쇠가 달라서 가짜 신분증을 만들 때 써요.
        private final RSAKey unrelated;
        // 생성자예요. 스프링이 이 클래스를 만들 때 한 번 실행돼요.
        // throws JOSEException 은 열쇠를 만들다 문제가 생기면 예외(문제 신호)를 밖으로 던진다는 뜻이에요.
        TestTime() throws JOSEException {
            // 2048 은 열쇠의 크기예요. 두 열쇠 모두 메모리에서 새로 만들고 파일로 저장하지 않아요.
            trusted = new RSAKeyGenerator(2048).keyID("fixture-key").generate();
            unrelated = new RSAKeyGenerator(2048).keyID("fixture-key").generate();
        }
        // @Bean: "이 메서드가 돌려주는 객체를 스프링이 만들어 보관해 달라"는 이름표예요.
        // @Primary: 진짜 부품과 가짜 부품이 둘 다 있으면 이쪽을 먼저 쓰라는 이름표예요.
        // 이 줄은 위의 CLIENT 를 구글 앱 번호로 쓰는 설정을 만들어요. 그래서 Google 로그인이 켜진 상태가 돼요.
        @Bean @Primary GoogleLoginConfig fixtureConfig() { return new GoogleLoginConfig(CLIENT); }
        // 아래 메서드는 신분증 검사기를 인터넷에 접속하지 않는 것으로 바꿔치기해요.
        @Bean @Primary
        GoogleCredentialVerifier offlineVerifier(GoogleLoginConfig config, Clock clock) {
            // 진짜 검사기는 구글 서버에서 열쇠를 받아 오지만, 여기서는 위에서 만든 trusted 열쇠의
            // 공개 부분만 넣어 줘요. 그래서 trusted 로 서명한 신분증만 통과해요.
            return new GoogleCredentialVerifier(config, clock, new ImmutableJWKSet<>(new JWKSet(trusted.toPublicJWK())));
        }
        // 서버가 쓰는 시계를 위의 now 를 알려 주는 가짜 시계로 바꿔요. 시간을 흘려보내는 시험을 하려는 거예요.
        // withZone(TimeConfig.ZONE) 은 서버와 같은 한국 시간대를 쓰게 맞춰요.
        @Bean @Primary Clock flowClock() { return ((InstantSource) () -> now).withZone(TimeConfig.ZONE); }
        // advance: 가짜 시계를 주어진 시간만큼 앞으로 돌려요. "5분이 지난 뒤"를 기다리지 않고 만들어요.
        void advance(Duration duration) { now = now.plus(duration); }
    }

    // @Autowired: 필요한 것을 스프링이 이 칸에 넣어 달라는 이름표예요.
    // mvc: 가짜 요청을 보내는 도구예요.
    @Autowired private MockMvc mvc;

    @Test
    void gisStyleNonceMatchesEntryScriptAndChangesOnEveryResponse() throws Exception {
        String previous = "";
        for (int i = 0; i < 2; i++) {
            var response = mvc.perform(get("/index.html")).andExpect(status().isOk()).andReturn().getResponse();
            String policy = response.getHeader("Content-Security-Policy");
            var match = java.util.regex.Pattern.compile("style-src 'self' 'nonce-([A-Za-z0-9+/]{24})'").matcher(policy);
            assertThat(match.find()).isTrue();
            String nonce = match.group(1);
            assertThat(nonce).isNotEqualTo(previous);
            assertThat(response.getContentAsString()).contains("<script nonce=\"" + nonce + "\" type=\"module\"");
            assertThat(policy).doesNotContain("unsafe-inline", "unsafe-eval");
            previous = nonce;
        }
    }
    // time: 위의 TestTime 이에요. 시계를 돌리고 열쇠를 꺼내 쓰려고 받아요.
    @Autowired private TestTime time;
    // users: 회원 장부 담당이에요. 회원이 만들어졌는지 안 만들어졌는지 확인할 때 써요.
    @Autowired private UserRepository users;
    // nonces: 일회용 번호를 보관하는 곳이에요. 번호표의 용도 검사를 직접 시험할 때 써요.
    @Autowired private GoogleNonceStore nonces;
    @MockitoBean private ReminderMailer mailer;
    private final Map<MockHttpSession, HttpHeaders> googleProofs = new IdentityHashMap<>();
    private final List<ReminderMailer.OutboxMail> signupOutbox = new CopyOnWriteArrayList<>();

    @BeforeEach
    void startNewGoogleRequestLimitWindow() {
        time.advance(Duration.ofMinutes(1));
        when(mailer.isVerificationMailAvailable()).thenReturn(true);
        when(mailer.outboxEnabled()).thenReturn(true);
        when(mailer.outboxMessages()).thenAnswer(invocation -> List.copyOf(signupOutbox));
        doAnswer(invocation -> {
            signupOutbox.add(new ReminderMailer.OutboxMail(System.currentTimeMillis(), "signup",
                    invocation.getArgument(0), "subject", "text", null, invocation.getArgument(1)));
            return null;
        }).when(mailer).sendSignupCode(anyString(), anyString());
    }

    // 아래는 테스트에서 되풀이해 쓰는 작은 도우미 메서드들이에요.
    // write: Google 주소 아래로 가는 POST 요청을 만들어요. 확인 표시(머리글), JSON 양식, 내용을 붙여요.
    // 확인 표시가 없으면 서버가 403 으로 막아서 실제 화면과 같은 표시를 붙여 둬요.
    // secure(true) 는 보안 연결(https)로 온 요청인 척해요.
    private static MockHttpServletRequestBuilder write(String path, String json) {
        return post(BASE + path).secure(true).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON).content(json);
    }
    // submit: 구글 신분증과 "이 기기에서 로그인 유지" 선택 여부를 담은 로그인 요청을 만들어요.
    private static MockHttpServletRequestBuilder submit(String credential, boolean remember) {
        return write("login", "{\"credential\":\"" + credential + "\",\"rememberMe\":" + remember + "}");
    }
    // link: 구글 신분증을 담은 "연결" 요청을 만들어요.
    private static MockHttpServletRequestBuilder link(String credential) {
        return write("link", "{\"credential\":\"" + credential + "\"}");
    }
    // Challenge: 서버가 건네준 일회용 번호(nonce)와, 그 번호를 보관 중인 세션을 묶은 작은 상자예요.
    // (문법) record 는 데이터를 담기만 하는 간단한 클래스예요.
    private record Challenge(MockHttpSession session, String nonce) {}
    // issue: 서버에 일회용 번호를 달라고 요청하고, 받은 번호와 세션을 Challenge 로 돌려줘요.
    // purpose 는 "login"(로그인용)이나 "link"(연결용)이고, existing 은 이미 로그인한 세션(없으면 null)이에요.
    private Challenge issue(String purpose, MockHttpSession existing) throws Exception {
        // 번호 요청을 만들어요. 본문 {"purpose":"login"} 처럼 용도를 적어요.
        var request = write("nonce", "{\"purpose\":\"" + purpose + "\"}");
        // 이미 있는 세션이 주어졌으면 그 세션을 요청에 붙여서 "그 사람이 보낸 것"으로 만들어요.
        if (existing != null) {
            request.session(existing);
            if ("link".equals(purpose) || "pair".equals(purpose) || "reauth".equals(purpose)) {
                request.header(PAGE_USER, existing.getAttribute(LoginSession.USER_ID));
            }
        }
        // 요청을 보내고 200(잘 됐어요)이 와야 해요. andReturn() 은 결과를 손에 받아 둬요.
        MvcResult result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        // 응답 JSON 에서 nonce 값을 꺼내요. JsonPath.read 의 "$.nonce" 는 "맨 위 nonce 칸"이라는 뜻이에요.
        String value = JsonPath.read(result.getResponse().getContentAsString(), "$.nonce");
        // 받은 번호가 비어 있지 않은지 확인해요.
        assertThat(value).isNotBlank();
        // 서버가 이 요청 때문에 만든 세션을 꺼내요. false 는 "없으면 새로 만들지 말라"는 뜻이에요.
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        // 번호를 주면서 세션도 만들어졌어야 해요. 번호는 그 세션에 보관되기 때문이에요.
        assertThat(session).isNotNull();
        return new Challenge(session, value);
    }
    // assertAnonymous: 이 세션이 로그인되지 않은 상태인지 확인해요. /api/auth/me 가 401(로그인이 필요해요)이어야 해요.
    private void assertAnonymous(MockHttpSession session) throws Exception {
        // 지금 누구냐고 묻는 가짜 GET 요청을 만들어요.
        var request = get(ME);
        // 세션이 있고 무효가 아니면 그 세션을 붙여서 물어봐요. null 이면 세션 없이 (쪽지도 없이) 물어봐요.
        if (session != null && !session.isInvalid()) request.session(session);
        // 로그인한 사람이 아니라서 401 이 와야 해요.
        mvc.perform(request).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 공개 설정 주소는 테스트용 앱 번호만 켜 주고 세션을 만들지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] /api/auth/google/config 는 "Google 로그인이 켜졌는지"와 앱 번호만 알려 줘요.
    //   이 요청 때문에 서버가 세션(번호표)을 새로 만들지는 않아요.
    // [왜 이 테스트가 있나요] 아무 확인 없이 받는 주소가 세션을 만들면, 아무나 번호표를 끝없이 만들게 돼요.
    // [따라가 보기] 1) config 를 GET 으로 불러요. 2) enabled=true 와 앱 번호가 같은지 봐요.
    //   3) 세션이 만들어지지 않았는지 봐요.
    @Test
    // 1단계. config 주소로 가짜 GET 요청을 보내서 200 이 오는지 확인해요.
    // 이 줄은 아래 두 줄과 이어진 한 문장이에요. andExpect(...) 는 "결과가 이래야 한다"고 확인하는 줄이고,
    // jsonPath("$.enabled") 는 응답 JSON 에서 enabled 칸 값을 보라는 뜻이에요.
    void publicConfigEnablesOnlyTheSyntheticClientWithoutStartingASession() throws Exception {
        MvcResult result = mvc.perform(get(BASE + "config")).andExpect(status().isOk())
                // enabled 가 true 이고, 앱 번호(clientId)가 위의 CLIENT 와 같아야 해요.
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.clientId").value(CLIENT)).andReturn();
        // 2단계. 서버가 세션을 만들었다면 getSession(false)가 그것을 돌려줘요. 비어 있어야 해요(null).
        assertThat(result.getRequest().getSession(false)).isNull();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 로그인하지 않은 사람은 상태 조회, 연결용 번호, 연결을 할 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 로그인하지 않은 사람이 status(연결 여부 조회), link 용 nonce 요청, link(연결)를 하면
    //   모두 401 로 막혀요.
    // [왜 이 테스트가 있나요] 이 셋이 열려 있으면 남의 계정에 구글 계정을 붙이는 길이 열려요.
    // [따라가 보기] 1) status 를 GET 으로 불러요. 2) 연결용 nonce 를 요청해요. 3) 연결을 요청해요. 모두 401 이에요.
    @Test
    void anonymousCannotInspectStatusRequestLinkNonceOrLink() throws Exception {
        // 1단계. 로그인 없이 연결 여부를 물으면 401 이에요.
        mvc.perform(get(BASE + "status")).andExpect(status().isUnauthorized());
        // 2단계. 로그인 없이 연결용 일회용 번호를 달라고 하면 401 이에요.
        mvc.perform(write("nonce", "{\"purpose\":\"link\"}")).andExpect(status().isUnauthorized());
        // 3단계. 로그인 없이 연결을 요청하면 401 이에요. "unverified" 는 아무 글자나 넣은 가짜 신분증이에요.
        mvc.perform(link("unverified")).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------------------
    // 테스트: Google 인증 요청은 확인 표시가 없으면 403 이다
    // ------------------------------------------------------------------------------
    // [지키는 약속] Google 인증의 모든 POST 요청은 확인 표시(X-Requested-With 머리글)가 없으면
    //   403(허용되지 않는 요청이에요)과 "잘못된 요청입니다." 문장을 받아요.
    // [왜 이 테스트가 있나요] 다른 사이트가 사용자 몰래 요청을 보내는 일을 막는 문지기가
    //   새로 생긴 Google 주소에서도 빠지지 않았는지 확인해요.
    @Test
    void csrfHeaderIsRequiredForAllGoogleWrites() throws Exception {
        for (String path : new String[]{"nonce", "login", "signup", "connect", "confirm", "link", "link/confirm",
                "pair", "unpair", "choose"}) {
            // 머리글 없이 빈 JSON {} 만 담아 POST 를 보내요. write 도우미는 확인 표시를 자동으로 붙이므로, 표시 없는 요청을 만들려고 여기서는 쓰지 않았어요.
            mvc.perform(post(BASE + path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    // 403 이 오고 message 칸이 "잘못된 요청입니다." 와 같아야 해요.
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("잘못된 요청입니다."));
        }
    }

    // signed: 테스트용 구글 신분증을 만들어서 글자로 돌려줘요.
    // label 은 사람 구별용 이름, nonce 는 신분증에 넣을 일회용 번호, signingKey 는 서명에 쓸 열쇠예요.
    // 열쇠를 trusted 로 주면 서버가 믿는 신분증, unrelated 로 주면 믿지 않는 가짜 신분증이 돼요.
    private String signed(String label, String nonce, RSAKey signingKey) throws JOSEException {
        return signed(label, email(label), nonce, signingKey);
    }

    private String signed(String label, String verifiedEmail, String nonce, RSAKey signingKey) throws JOSEException {
        // 신분증 내용(claims)을 채워요. issuer 는 발급처(구글 주소), audience 는 이 신분증이 어느 사이트용인지(CLIENT),
        // subject 는 구글 쪽 사람 번호예요. 모두 테스트용으로 지어낸 값이에요.
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer("https://accounts.google.com").audience(CLIENT)
                // 이메일과 "이메일 확인을 마쳤다(email_verified)" 표시를 넣어요.
                .subject("fixture-subject-" + label).claim("email", verifiedEmail).claim("email_verified", true)
                // 발급 시각은 가짜 시계의 지금이고, 만료는 1시간(3600초) 뒤예요.
                .issueTime(Date.from(time.now)).expirationTime(Date.from(time.now.plusSeconds(3600)))
                // 일회용 번호를 넣고 build() 로 내용을 완성해요.
                .claim("nonce", nonce).build();
        // 서명 방식(RS256)과 열쇠 이름표를 머리에 적은 신분증 틀을 만들어요.
        SignedJWT token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("fixture-key").build(), claims);
        // 주어진 열쇠로 서명해요. 서명은 "이 열쇠를 가진 사람이 만들었다"는 도장이에요.
        token.sign(new RSASSASigner(signingKey));
        // 서명을 마친 신분증을 한 줄 글자로 바꿔서 돌려줘요.
        return token.serialize();
    }

    // verified: 서버가 믿는 열쇠(trusted)로 서명한 진짜 신분증을 만들어요.
    private String verified(String label, String nonce) throws JOSEException {
        return signed(label, nonce, time.trusted);
    }

    // email: 사람 구별용 이름(label)으로 테스트용 이메일을 만들어요. 예: google-fixture-once@example.com
    private static String email(String label) { return "google-fixture-" + label + "@example.com"; }

    // ------------------------------------------------------------------------------
    // 테스트: 한 세션용으로 서명된 신분증은 다른 세션이 쓸 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 일회용 번호는 그것을 받은 세션에서만 통해요. 다른 세션이 같은 신분증을 내면
    //   401 이고, 로그인도 회원 생성도 일어나지 않아요.
    // [왜 이 테스트가 있나요] 남이 가로챈 신분증을 자기 세션에서 써서 로그인하는 길을 막는 약속이에요.
    // [따라가 보기] 1) 세션 둘이 각자 번호를 받아요. 2) 첫 번째 번호가 든 신분증을 두 번째 세션이 내요.
    //   3) 401 이고 회원도 없어요. 4) 첫 번째 세션이 내면 가입 여부를 물어요.
    @Test
    void signedCredentialForOneSessionIsNotAcceptedByAnother() throws Exception {
        // 1단계. 서로 다른 세션 두 개가 각자 로그인용 번호를 받아요. 번호가 달라야 해요.
        Challenge first = issue("login", null);
        Challenge second = issue("login", null);
        assertThat(second.nonce()).isNotEqualTo(first.nonce());
        // 2단계. 첫 번째 번호가 든 진짜 신분증을 만들어요.
        String credential = verified("binding", first.nonce());
        // 그 신분증을 두 번째 세션이 내면 번호가 맞지 않아서 401 이에요.
        mvc.perform(submit(credential, false).session(second.session())).andExpect(status().isUnauthorized());
        // 두 번째 세션은 여전히 로그인되지 않은 상태예요.
        assertAnonymous(second.session());
        // 이 이메일로 회원이 만들어지지 않았는지 확인해요(isFalse).
        assertThat(users.existsByEmail(email("binding"))).isFalse();
        // 3단계. 첫 번째 세션은 같은 신분증으로 가입 티켓을 받을 수 있어요.
        var pending = requestSignup("binding", first.session(), credential, false);
        completeSignup(pending, false);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 이미 쓴 연결용 번호는 같은 세션에서도 두 번 통하지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 연결용 일회용 번호로 연결에 한 번 성공하면, 같은 신분증으로 다시 연결하는 요청은
    //   401 이에요. 로그인 상태는 그대로 유지돼요.
    // [왜 이 테스트가 있나요] 한 번 쓴 번호가 남아 있으면 같은 신분증을 다시 쓰는 공격을 막지 못해요.
    // [따라가 보기] 1) 가입하고 로그인해요. 2) 연결용 번호를 받고 신분증을 만들어요.
    //   3) 연결 요청이 204 로 성공해요. 4) 똑같이 한 번 더 보내면 401 이에요.
    @Test
    void previouslyConsumedLinkChallengeIsNotAcceptedTwiceInSameSession() throws Exception {
        // 1단계. 테스트용 회원을 가입시키고 로그인된 세션을 받아요. 계정 번호(id)는 세션에서 꺼내 둬요.
        String label = "once";
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        Object id = session.getAttribute(LoginSession.USER_ID);
        // 2단계. 연결용 일회용 번호를 받고, 그 번호가 든 신분증을 만들어요.
        Challenge challenge = issue("link", session);
        String credential = verified(label, challenge.nonce());
        // 3단계. 연결해요. X-Planner-User 머리글에 계정 번호를 붙여요. 204(잘 됐고 돌려줄 내용은 없어요)예요.
        mvc.perform(asSettings(session, link(credential))).andExpect(status().isNoContent());
        // 4단계. 똑같은 신분증으로 다시 연결하면, 번호는 처음 쓸 때 이미 지워졌으므로 401 이에요.
        mvc.perform(asSettings(session, link(credential))).andExpect(status().isUnauthorized());
        // 마지막으로 로그인 상태가 깨지지 않았는지 /me 로 확인해요. 같은 계정 번호가 돌아와야 해요.
        mvc.perform(get(ME).session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 만료된 번호로는 로그인도, 기억 쪽지도 만들 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 번호를 받고 5분이 지나면(5분 1초 뒤) 로그인은 401 이에요. 로그인 세션도,
    //   "이 기기에서 로그인 유지" 쪽지도, 회원도 생기지 않아요.
    // [왜 이 테스트가 있나요] 번호가 영원히 살아 있으면, 오래전에 가로챈 신분증으로 나중에 들어올 수 있어요.
    // [따라가 보기] 1) 번호와 신분증을 받아요. 2) 가짜 시계를 5분 1초 돌려요.
    //   3) 기억 켜고 로그인하면 401 이에요. 4) 쪽지 없음, 로그인 안 됨, 회원 없음을 확인해요.
    @Test
    void expiredChallengeCannotCreateLoginOrPersistentCookie() throws Exception {
        // 1단계. 로그인용 번호를 받고, 그 번호가 든 신분증을 만들어요.
        Challenge challenge = issue("login", null);
        String credential = verified("expired", challenge.nonce());
        // 2단계. 시계를 5분 1초 앞으로 돌려요. 번호의 유효 시간(5분)이 막 지난 때예요.
        time.advance(Duration.ofMinutes(5).plusSeconds(1));
        // 3단계. 로그인 유지를 켜고(true) 신분증을 내요. 401 이어야 해요.
        var denied = mvc.perform(submit(credential, true).session(challenge.session()))
                .andExpect(status().isUnauthorized()).andReturn();
        // 응답에 PLANNER_REMEMBER 쪽지가 없어야 해요(null). 쪽지가 있으면 거절했는데도 기기에 로그인이 남아요.
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
        // 세션도 로그인되지 않은 상태예요.
        assertAnonymous(challenge.session());
        // 회원도 만들어지지 않았어요.
        assertThat(users.existsByEmail(email("expired"))).isFalse();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 로그인용 번호와 연결용 번호는 같은 세션에서도 서로 바꿔 쓸 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 번호는 용도(로그인, 연결)가 정해져 있어요. 로그인용 번호를 연결에 쓰거나 그 반대로
    //   쓰면 거절돼요.
    // [왜 이 테스트가 있나요] 용도를 구분하지 않으면, 로그인용으로 받은 번호로 연결을 시도하는 식의
    //   엇갈린 사용이 통과할 수 있어요.
    // [따라가 보기] 1) 같은 세션에 두 용도의 번호를 만들어요. 2) 용도가 다른 번호를 꺼내면 401 이에요.
    //   3) 각 번호는 자기 짝(같은 용도) 번호와만 맞아요.
    @Test
    // 이 테스트는 가짜 요청이 아니라 GoogleNonceStore 를 직접 불러서 확인해요.
    // throws 가 없는 이유는 내부에서 예외를 직접 받아 확인하기 때문이에요.
    void loginAndLinkNoncesAreNotInterchangeableInTheSameSession() {
        // 실제 HTTP 에서는 로그인 전과 후에 세션 ID 도 달라져요. 여기서는 같은 세션으로 고정해서
        // 번호의 "용도"를 검사하는 부분만 따로 떼어 확인해요.
        // 가짜 세션을 하나 만들어요.
        var session = new MockHttpSession();
        // 이 세션 주인의 계정 번호를 1 로 정해요. 1L 의 L 은 큰 정수(Long)라는 표시예요.
        Long owner = 1L;
        // 세션에 "로그인한 사람은 1번"이라고 적어 둬요. 연결용 번호는 로그인한 사람에게만 줘요.
        session.setAttribute(LoginSession.USER_ID, owner);
        // 로그인용 번호(login)를 받아요. 주인은 없어요(null).
        String login = nonces.issue(session, GoogleNonceStore.Purpose.LOGIN, null);
        // 로그인용만 받은 상태에서 연결용을 꺼내려 하면 예외가 나요. 그 예외가 401 인지 확인해요.
        // (문법) assertThatThrownBy(...) 는 "이 일을 하면 예외가 나야 한다"고 확인해요.
        // ()-> ... 는 이름 없는 짧은 메서드(람다)로, 검사할 일을 그 안에 적어요.
        assertThatThrownBy(() -> nonces.take(session, GoogleNonceStore.Purpose.LINK, owner))
                // 예외가 ResponseStatusException 이고 상태 코드가 401 이어야 해요.
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
        // 이제 연결용 번호(link)를 받아요. 주인은 1번이에요.
        String link = nonces.issue(session, GoogleNonceStore.Purpose.LINK, owner);
        // 연결용 일회용 번호 상자(Challenge)와 로그인용 일회용 번호 상자(Challenge)를 각각 꺼내요. 꺼내면 보관함에서는 지워져요.
        var linkChallenge = nonces.take(session, GoogleNonceStore.Purpose.LINK, owner);
        var loginChallenge = nonces.take(session, GoogleNonceStore.Purpose.LOGIN, null);
        // 연결용 상자에 로그인용 번호를 맞춰 보면 거절돼요. 반대도 마찬가지예요.
        assertThatThrownBy(() -> nonces.match(linkChallenge, login)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> nonces.match(loginChallenge, link)).isInstanceOf(ResponseStatusException.class);
        // 자기 짝의 번호끼리는 맞춰 보면 예외 없이 통과해요. 거절이 번호 자체가 아니라 용도 때문이라는 증거예요.
        nonces.match(linkChallenge, link);
        nonces.match(loginChallenge, login);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 화면의 계정이 없거나 세션과 다르면 연결용 번호도 연결도 거절된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 연결용 nonce 요청과 연결 요청에 X-Planner-User 머리글이 없거나 세션의 계정과
    //   다르면(-1) 409(이미 있는 것과 부딪혀요) 로 거절돼요.
    // [왜 이 테스트가 있나요] 다른 탭에서 계정이 바뀐 뒤 옛 화면이 연결을 요청해서, 엉뚱한 계정에 구글이
    //   붙는 사고를 막는 약속이에요.
    // [따라가 보기] 1) 가입하고 로그인해요. 2) 머리글 없이, -1 로 연결용 번호를 요청하면 409 예요.
    //   3) 올바르게 번호를 받은 뒤, 머리글 없이 또는 -1 로 연결하면 409 예요.
    @Test
    void missingOrMismatchedPageAccountCannotIssueLinkNonceOrSubmitLink() throws Exception {
        // 1단계. 테스트용 회원을 가입시키고 로그인된 세션을 받아요.
        String label = "account";
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        // 2단계. 계정 번호 머리글 없이 연결용 번호를 요청하면 409 예요.
        mvc.perform(write("nonce", "{\"purpose\":\"link\"}").session(session)).andExpect(status().isConflict());
        // 존재하지 않는 계정 번호(-1)를 붙이면 세션의 계정과 달라서 역시 409 예요.
        mvc.perform(write("nonce", "{\"purpose\":\"link\"}").session(session).header("X-Planner-User", -1))
                .andExpect(status().isConflict());
        // 3단계. issue 도우미가 올바른 머리글을 붙여 번호를 받고, 신분증을 만들어요.
        Challenge challenge = issue("link", session);
        String credential = verified(label, challenge.nonce());
        // 이번에는 번호는 올바른데 연결 요청에 머리글이 빠졌어요. 409 예요.
        mvc.perform(link(credential).session(session)).andExpect(status().isConflict());
        // 머리글이 -1 이면 세션의 계정과 달라서 409 예요.
        mvc.perform(link(credential).session(session).header("X-Planner-User", -1)).andExpect(status().isConflict());
    }

    private void assertUnlinked(MockHttpSession local) throws Exception {
        mvc.perform(get(BASE + "status").session(local)).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(false));
    }

    @Test
    void googleSubmissionsShareOneIpLimitAndCountEachRequestOnce() throws Exception {
        var local = TestAccounts.signUpAndLogin(mvc, email("submit-limit"), "기존회원");
        var pending = requestSignup("submit-retry");
        for (int round = 0; round < 4; round++) {
            for (String path : new String[]{"confirm", "signup", "connect", "choose"}) {
                mvc.perform(write(path, "{}")).andExpect(status().isConflict());
            }
            mvc.perform(asSettings(local, write("link/confirm", "{}"))).andExpect(status().isConflict());
            mvc.perform(asSettings(local, write("pair", "{}"))).andExpect(status().isUnauthorized());
            mvc.perform(asSettings(local, unpair(1))).andExpect(status().isConflict());
        }
        mvc.perform(asSettings(local, link("invalid"))).andExpect(status().isUnauthorized());

        for (var request : new MockHttpServletRequestBuilder[]{
                signup(pending.ticket(), true).session(pending.session()), write("confirm", "{}"),
                write("connect", "{}"), write("choose", "{}"), write("login", "{}"),
                asSettings(local, write("link/confirm", "{}")), asSettings(local, write("pair", "{}")),
                asSettings(local, unpair(1)), asSettings(local, link("invalid"))}) {
            mvc.perform(request).andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After", "60"));
        }
        assertAnonymous(pending.session());
        assertThat(users.existsByEmail(email(pending.label()))).isFalse();
        mvc.perform(write("choose", "{}").with(req -> { req.setRemoteAddr("192.0.2.1"); return req; }))
                .andExpect(status().isConflict());
        time.advance(Duration.ofMinutes(1));
        completeSignup(pending, true);
    }

    @Test
    void pairLookupSharesTheNonceLimitButNotTheSubmissionLimit() throws Exception {
        var local = TestAccounts.signUpAndLogin(mvc, email("lookup-limit"), "기존회원");
        var pending = requestSignup("lookup-signup");
        for (int i = 1; i < 60; i++) {
            mvc.perform(as(local, get(BASE + "pair"))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.linked").value(false));
        }
        mvc.perform(as(local, get(BASE + "pair"))).andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "60"));
        mvc.perform(write("nonce", "{\"purpose\":\"login\"}")).andExpect(status().isTooManyRequests());
        mvc.perform(get(BASE + "config")).andExpect(status().isOk());
        completeSignup(pending, false);
    }

    private record PendingSignup(MockHttpSession session, String ticket, String label) {}

    private PendingSignup requestSignup(String label) throws Exception {
        Challenge login = issue("login", null);
        return requestSignup(label, login.session(), verified(label, login.nonce()), true);
    }

    private PendingSignup requestSignup(String label, MockHttpSession session, String credential, boolean remember) throws Exception {
        long before = users.count();
        var result = mvc.perform(submit(credential, remember).session(session))
                .andExpect(status().isConflict())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("GOOGLE_SIGNUP_REQUIRED"))
                .andExpect(jsonPath("$.message").isString()).andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.email").value(email(label)))
                .andExpect(jsonPath("$.linkTicket").doesNotExist())
                .andExpect(jsonPath("$.signupTicket").isString()).andReturn();
        String ticket = JsonPath.read(result.getResponse().getContentAsString(), "$.signupTicket");
        assertThat(ticket).isNotBlank();
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(session);
        assertThat(users.count()).isEqualTo(before);
        assertThat(users.existsByEmail(email(label))).isFalse();
        return new PendingSignup(session, ticket, label);
    }

    private static MockHttpServletRequestBuilder signup(String ticket, boolean remember) {
        return write("signup", """
                {"signupTicket":"%s","rememberMe":%s}
                """.formatted(ticket, remember));
    }

    private MvcResult completeSignup(PendingSignup pending, boolean remember) throws Exception {
        long before = users.count();
        String expectedEmail = email(pending.label());
        var result = mvc.perform(signup(pending.ticket(), remember).session(pending.session()))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value(expectedEmail)).andReturn();
        assertThat(users.count()).isEqualTo(before + 1);
        Long id = users.findByEmail(expectedEmail).orElseThrow().getId();
        Number responseId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        assertThat(responseId.longValue()).isEqualTo(id);
        var loggedIn = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(loggedIn).isNotNull();
        mvc.perform(get(ME).session(loggedIn)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        mvc.perform(get(BASE + "status").session(loggedIn)).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(true));
        return result;
    }

    private record PendingLink(MockHttpSession session, String ticket) {}

    private PendingLink requestLink(String label) throws Exception {
        Challenge login = issue("login", null);
        var result = mvc.perform(submit(verified(label, login.nonce()), true).session(login.session()))
                .andExpect(status().isConflict())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("GOOGLE_LINK_REQUIRED"))
                .andExpect(jsonPath("$.email").value(email(label)))
                .andExpect(jsonPath("$.message").isString()).andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.signupTicket").doesNotExist())
                .andExpect(jsonPath("$.linkTicket").isString()).andReturn();
        String ticket = JsonPath.read(result.getResponse().getContentAsString(), "$.linkTicket");
        assertThat(ticket).isNotBlank();
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(login.session());
        return new PendingLink(login.session(), ticket);
    }

    private static MockHttpServletRequestBuilder confirm(String ticket, String password, boolean remember) {
        return write("confirm", """
                {"linkTicket":"%s","password":"%s","rememberMe":%s}
                """.formatted(ticket, password, remember));
    }

    private void expectExpiredTicket(MockHttpSession session, String ticket) throws Exception {
        var result = mvc.perform(confirm(ticket, PASSWORD, true).session(session))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GOOGLE_LINK_EXPIRED")).andReturn();
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(session);
    }

    private void expectSignupDenied(MockHttpSession session, String ticket, String code) throws Exception {
        long before = users.count();
        var request = signup(ticket, true);
        if (session != null) request.session(session);
        var denied = mvc.perform(request).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(code)).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous((MockHttpSession) denied.getRequest().getSession(false));
        assertThat(users.count()).isEqualTo(before);
    }

    @Test
    void signupRequiresTheIssuingSessionAndTheExactTicket() throws Exception {
        var pending = requestSignup("signup-binding");
        String ticket = pending.ticket();
        expectSignupDenied(null, ticket, "GOOGLE_SIGNUP_EXPIRED");
        expectSignupDenied(new MockHttpSession(), ticket, "GOOGLE_SIGNUP_EXPIRED");
        String altered = tampered(ticket);
        expectSignupDenied(pending.session(), altered, "GOOGLE_SIGNUP_EXPIRED");
        assertThat(users.existsByEmail(email(pending.label()))).isFalse();
    }

    @Test
    void signupTicketExpiresAtFiveMinutes() throws Exception {
        var pending = requestSignup("signup-expiry");
        time.advance(Duration.ofMinutes(5));
        expectSignupDenied(pending.session(), pending.ticket(), "GOOGLE_SIGNUP_EXPIRED");
    }

    @Test
    void signupAndLinkTicketsAreNotInterchangeable() throws Exception {
        String localLabel = "signup-link";
        var local = TestAccounts.signUpAndLogin(mvc, email(localLabel), "테스트");
        var link = requestLink(localLabel);
        expectSignupDenied(link.session(), link.ticket(), "GOOGLE_SIGNUP_EXPIRED");
        assertUnlinked(local);

        var pending = requestSignup("signup-confirm");
        expectExpiredTicket(pending.session(), pending.ticket());
        assertThat(users.existsByEmail(email(pending.label()))).isFalse();
    }

    @Test
    void reissuingLoginInTheSameSessionReplacesTheSignupTicket() throws Exception {
        var old = requestSignup("signup-old");
        Challenge next = issue("login", old.session());
        expectSignupDenied(old.session(), old.ticket(), "GOOGLE_SIGNUP_EXPIRED");
        String label = "signup-new";
        var replacement = requestSignup(label, next.session(), verified(label, next.nonce()), false);
        assertThat(replacement.ticket()).isNotEqualTo(old.ticket());
        expectSignupDenied(old.session(), old.ticket(), "GOOGLE_SIGNUP_EXPIRED");
        completeSignup(replacement, false);
        assertThat(users.existsByEmail(email(old.label()))).isFalse();
        expectSignupDenied(new MockHttpSession(), replacement.ticket(), "GOOGLE_SIGNUP_EXPIRED");
    }

    @Test
    void signupCannotClaimAnEmailRegisteredAfterThePrompt() throws Exception {
        var pending = requestSignup("signup-email-race");
        var local = TestAccounts.signUpAndLogin(mvc, email(pending.label()), "테스트");
        expectSignupDenied(pending.session(), pending.ticket(), "GOOGLE_SIGNUP_CONFLICT");
        assertUnlinked(local);
        requestLink(pending.label());
    }

    @Test
    void signupCannotClaimASubjectLinkedAfterThePromptEvenWhenTheEmailIsFree() throws Exception {
        var pending = requestSignup("signup-subject-race");
        String ownerEmail = email("signup-subject-owner");
        var local = TestAccounts.signUpAndLogin(mvc, ownerEmail, "테스트");
        Object ownerId = local.getAttribute(LoginSession.USER_ID);
        Challenge challenge = issue("link", local);
        String credential = signed(pending.label(), ownerEmail, challenge.nonce(), time.trusted);
        mvc.perform(asSettings(local, link(credential)))
                .andExpect(status().isNoContent());

        expectSignupDenied(pending.session(), pending.ticket(), "GOOGLE_SIGNUP_CONFLICT");
        assertThat(users.existsByEmail(email(pending.label()))).isFalse();
        Challenge login = issue("login", null);
        mvc.perform(submit(verified(pending.label(), login.nonce()), false).session(login.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(ownerId))
                .andExpect(jsonPath("$.email").value(ownerEmail));
    }

    private record PlannerData(Object userId, long userCount, Number scheduleId, Number teamId) {}

    private PlannerData createPlannerData(MockHttpSession local) throws Exception {
        var schedule = mvc.perform(post("/api/schedules").session(local).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"date":"2030-01-15","startTime":"09:00","title":"개인 일정","privateToMe":true}
                                """))
                .andExpect(status().isCreated()).andReturn();
        Number scheduleId = JsonPath.read(schedule.getResponse().getContentAsString(), "$.id");
        var team = mvc.perform(post("/api/teams").session(local).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"기존 팀\"}"))
                .andExpect(status().isCreated()).andReturn();
        Number teamId = JsonPath.read(team.getResponse().getContentAsString(), "$.team.id");
        return new PlannerData(local.getAttribute(LoginSession.USER_ID), users.count(), scheduleId, teamId);
    }

    private void assertPlannerData(MockHttpSession fresh, PlannerData data) throws Exception {
        mvc.perform(get(ME).session(fresh)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(data.userId()));
        mvc.perform(get(BASE + "status").session(fresh)).andExpect(status().isOk()).andExpect(jsonPath("$.linked").value(true));
        mvc.perform(get("/api/calendar").session(fresh).param("month", "2030-01"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.schedules.length()").value(1))
                .andExpect(jsonPath("$.schedules[0].id").value(data.scheduleId()))
                .andExpect(jsonPath("$.schedules[0].title").value("개인 일정"))
                .andExpect(jsonPath("$.schedules[0].privateToMe").value(true));
        mvc.perform(get("/api/teams/me").session(fresh)).andExpect(status().isOk())
                .andExpect(jsonPath("$.team.id").value(data.teamId())).andExpect(jsonPath("$.team.name").value("기존 팀"))
                .andExpect(jsonPath("$.team.members[0].id").value(data.userId()));
        assertThat(users.count()).isEqualTo(data.userCount());
    }

    @Test
    void passwordConfirmationPreservesOriginalUserPrivateScheduleAndTeamOnFreshGoogleLogin() throws Exception {
        String label = "confirmed";
        var local = TestAccounts.surveyed(mvc, email(label), "테스트", "STUDENT", "TEAM");
        Object userId = local.getAttribute(LoginSession.USER_ID);
        var data = createPlannerData(local);
        local.invalidate();

        PendingLink pending = requestLink(label);
        var confirmed = mvc.perform(confirm(pending.ticket(), PASSWORD, false).session(pending.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(userId))
                .andExpect(jsonPath("$.email").value(email(label))).andExpect(jsonPath("$.nickname").value("테스트"))
                .andExpect(jsonPath("$.situation").value("STUDENT")).andExpect(jsonPath("$.useType").value("TEAM"))
                .andReturn();
        assertThat(confirmed.getResponse().getCookie(COOKIE)).isNull();
        assertThat(pending.session().isInvalid()).isTrue();
        var linked = (MockHttpSession) confirmed.getRequest().getSession(false);
        mvc.perform(get(BASE + "status").session(linked)).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(true));
        linked.invalidate();
        expectExpiredTicket(new MockHttpSession(), pending.ticket());

        Challenge login = issue("login", null);
        var result = mvc.perform(submit(verified(label, login.nonce()), false).session(login.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(userId)).andReturn();
        var fresh = (MockHttpSession) result.getRequest().getSession(false);
        assertPlannerData(fresh, data);
    }

    private static String localEmail(String label) { return "planner-fixture-" + label + "@naver.com"; }

    private static MockHttpServletRequestBuilder connect(String ticket, String email, String password, boolean remember) {
        return write("connect", """
                {"signupTicket":"%s","email":"%s","password":"%s","rememberMe":%s}
                """.formatted(ticket, email, password, remember));
    }

    private static MockHttpServletRequestBuilder confirmLink(String ticket, String password) {
        return write("link/confirm", """
                {"linkTicket":"%s","password":"%s"}
                """.formatted(ticket, password));
    }

    private String requestDifferentEmailLink(MockHttpSession local, String label) throws Exception {
        String credential = verified(label, issue("link", local).nonce());
        var prompt = mvc.perform(asSettings(local, link(credential)))
                .andExpect(status().isConflict()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("GOOGLE_DIFFERENT_EMAIL"))
                .andExpect(jsonPath("$.email").value(email(label)))
                .andExpect(jsonPath("$.signupTicket").doesNotExist()).andExpect(jsonPath("$.linkTicket").isString()).andReturn();
        String ticket = JsonPath.read(prompt.getResponse().getContentAsString(), "$.linkTicket");
        assertThat(ticket).isNotBlank();
        assertThat(prompt.getResponse().getCookie(COOKIE)).isNull();
        assertUnlinked(local);
        return ticket;
    }

    private static MockHttpServletRequestBuilder passwordLogin(String email) {
        return post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"%s"}
                """.formatted(email, PASSWORD));
    }

    private MockHttpSession loginWithPassword(String email) throws Exception {
        var result = mvc.perform(passwordLogin(email)).andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private void assertBothLogins(String label, PlannerData data) throws Exception {
        var login = issue("login", null);
        var google = submit(verified(label, login.nonce()), false).session(login.session());
        for (var request : new MockHttpServletRequestBuilder[]{google, passwordLogin(localEmail(label))}) {
            var result = mvc.perform(request).andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(data.userId())).andExpect(jsonPath("$.email").value(localEmail(label)))
                    .andExpect(jsonPath("$.nickname").value("기존회원")).andExpect(jsonPath("$.situation").value("STUDENT"))
                    .andExpect(jsonPath("$.useType").value("TEAM")).andReturn();
            var session = (MockHttpSession) result.getRequest().getSession(false);
            assertPlannerData(session, data);
            session.invalidate();
        }
        assertThat(users.existsByEmail(email(label))).isFalse();
    }

    private void expectInvalidPassword(MockHttpServletRequestBuilder request) throws Exception {
        var denied = mvc.perform(request).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GOOGLE_PASSWORD_INVALID")).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void signupTicketCanConnectAnExistingMemberWithoutCreatingAnotherUser(boolean remember) throws Exception {
        String label = "connect-" + remember;
        String target = localEmail(label);
        var local = TestAccounts.surveyed(mvc, target, "기존회원", "STUDENT", "TEAM");
        var data = createPlannerData(local);
        var login = issue("login", null);
        var pending = requestSignup(label, login.session(), verified(label, login.nonce()), !remember);
        String ticket = pending.ticket();
        expectInvalidPassword(connect(ticket, localEmail("missing"), PASSWORD, true).session(pending.session()));
        expectInvalidPassword(connect(ticket, target, "wrong-password", true).session(pending.session()));
        assertAnonymous(pending.session());
        assertUnlinked(local);

        time.advance(Duration.ofMinutes(5).minusSeconds(1));
        var connected = mvc.perform(connect(ticket, target, PASSWORD, remember).session(pending.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(data.userId()))
                .andExpect(jsonPath("$.email").value(target)).andExpect(jsonPath("$.nickname").value("기존회원"))
                .andExpect(jsonPath("$.situation").value("STUDENT")).andExpect(jsonPath("$.useType").value("TEAM")).andReturn();
        assertSessionAndRememberMe(pending.session(), connected, target, remember);
        assertBothLogins(label, data);
    }

    @Test
    void signedInMemberCanRetryDifferentEmailLinkWithoutChangingTheSessionOrPlannerData() throws Exception {
        String label = "manual-link";
        var local = TestAccounts.surveyed(mvc, localEmail(label), "기존회원", "STUDENT", "TEAM");
        var data = createPlannerData(local);
        String ticket = requestDifferentEmailLink(local, label);
        expectInvalidPassword(asSettings(local, confirmLink(ticket, "wrong-password")));
        assertUnlinked(local);
        time.advance(Duration.ofMinutes(5).minusSeconds(1));
        var linked = mvc.perform(asSettings(local, confirmLink(ticket, PASSWORD))).andExpect(status().isNoContent()).andReturn();
        assertThat(linked.getResponse().getCookie(COOKIE)).isNull();
        mvc.perform(asSettings(local, confirmLink(ticket, PASSWORD))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GOOGLE_LINK_EXPIRED"));
        assertPlannerData(local, data);
        local.invalidate();
        assertBothLogins(label, data);
    }

    private static String tampered(String ticket) {
        return (ticket.startsWith("a") ? "b" : "a") + ticket.substring(1);
    }

    private void expectConnectDenied(MockHttpSession session, String ticket, String target) throws Exception {
        var denied = mvc.perform(connect(ticket, target, PASSWORD, true).session(session))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GOOGLE_LINK_EXPIRED")).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(session);
    }

    @Test
    void connectRequiresAnExactUnexpiredSignupTicketInItsOriginalAnonymousSession() throws Exception {
        String target = localEmail("connect-binding");
        var local = TestAccounts.signUpAndLogin(mvc, target, "기존회원");
        var pending = requestSignup("connect-binding");
        var remembered = completeSignup(requestSignup("connect-remembered"), true).getResponse().getCookie(COOKIE);
        mvc.perform(connect(pending.ticket(), target, PASSWORD, false).session(pending.session()).cookie(remembered))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(get(ME).cookie(remembered)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email("connect-remembered")));
        expectConnectDenied(new MockHttpSession(), pending.ticket(), target);
        expectConnectDenied(pending.session(), tampered(pending.ticket()), target);
        time.advance(Duration.ofMinutes(5));
        expectConnectDenied(pending.session(), pending.ticket(), target);
        assertUnlinked(local);
        assertThat(users.existsByEmail(email(pending.label()))).isFalse();
    }

    @Test
    void manualConfirmationRequiresTheIssuingLoginSessionPageUserAndExactTicketForFiveMinutes() throws Exception {
        String target = localEmail("manual-binding");
        var local = TestAccounts.signUpAndLogin(mvc, target, "기존회원");
        var sameMember = loginWithPassword(target);
        String ticket = requestDifferentEmailLink(local, "manual-binding");
        mvc.perform(confirmLink(ticket, PASSWORD).header(PAGE_USER, local.getAttribute(LoginSession.USER_ID)))
                .andExpect(status().isUnauthorized());
        mvc.perform(confirmLink(ticket, PASSWORD).session(local)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(confirmLink(ticket, PASSWORD).session(local).header(PAGE_USER, -1)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(asSettings(sameMember, confirmLink(ticket, PASSWORD))).andExpect(status().isConflict());
        mvc.perform(asSettings(local, confirmLink(tampered(ticket), PASSWORD))).andExpect(status().isConflict());
        time.advance(Duration.ofMinutes(5));
        mvc.perform(asSettings(local, confirmLink(ticket, PASSWORD))).andExpect(status().isConflict());
        assertUnlinked(local);
    }

    @Test
    void signupAndAnonymousConfirmationCannotSubstituteForManualLinkOrEachOther() throws Exception {
        String label = "link-purpose";
        String target = localEmail(label);
        var local = TestAccounts.signUpAndLogin(mvc, target, "기존회원");
        var sameEmail = TestAccounts.signUpAndLogin(mvc, email(label), "다른회원");
        var same = requestLink(label);
        expectConnectDenied(same.session(), same.ticket(), target);
        String manual = requestDifferentEmailLink(local, "manual-purpose");
        var signup = requestSignup("signup-purpose");
        mvc.perform(asSettings(local, confirmLink(same.ticket(), PASSWORD))).andExpect(status().isConflict());
        mvc.perform(asSettings(local, confirmLink(signup.ticket(), PASSWORD))).andExpect(status().isConflict());
        expectConnectDenied(signup.session(), manual, target);
        expectExpiredTicket(same.session(), manual);
        mvc.perform(confirm(manual, PASSWORD, true).session(local)).andExpect(status().isConflict());
        mvc.perform(connect(signup.ticket(), target, PASSWORD, true).session(local)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        assertUnlinked(local);
        assertUnlinked(sameEmail);
    }

    @ParameterizedTest
    @ValueSource(strings = {"email", "subject", "member"})
    void bothPathsRecheckGoogleEmailSubjectAndLocalMembershipAtConfirmation(String claimed) throws Exception {
        String label = "claim-" + claimed;
        String target = localEmail(label);
        var local = TestAccounts.signUpAndLogin(mvc, target, "기존회원");
        var pending = requestSignup(label);
        String manual = requestDifferentEmailLink(local, label);
        if (claimed.equals("email")) {
            var owner = TestAccounts.signUpAndLogin(mvc, email(label), "다른회원");
            assertUnlinked(owner);
        } else {
            boolean sameMember = claimed.equals("member");
            String ownerEmail = sameMember ? target : localEmail("claim-owner");
            var owner = sameMember ? loginWithPassword(target) : TestAccounts.signUpAndLogin(mvc, ownerEmail, "다른회원");
            String subject = sameMember ? "already-linked" : label;
            String proof = signed(subject, ownerEmail, issue("link", owner).nonce(), time.trusted);
            mvc.perform(asSettings(owner, link(proof))).andExpect(status().isNoContent());
        }
        long before = users.count();
        var denied = mvc.perform(connect(pending.ticket(), target, PASSWORD, true).session(pending.session()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GOOGLE_LINK_CONFLICT")).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(pending.session());
        mvc.perform(asSettings(local, confirmLink(manual, PASSWORD))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GOOGLE_LINK_CONFLICT"));
        assertThat(users.count()).isEqualTo(before);
        if (claimed.equals("member")) {
            var login = issue("login", null);
            String original = signed("already-linked", target, login.nonce(), time.trusted);
            mvc.perform(submit(original, false).session(login.session())).andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(local.getAttribute(LoginSession.USER_ID)));
        } else {
            assertUnlinked(local);
        }
        if (claimed.equals("subject")) {
            String proof = verified(label, issue("link", local).nonce());
            mvc.perform(asSettings(local, link(proof))).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("GOOGLE_LINK_CONFLICT"))
                    .andExpect(jsonPath("$.linkTicket").doesNotExist());
            assertUnlinked(local);
        }
    }

    @Test
    void wrongPasswordDoesNotLinkAndSameTicketCanBeRetriedBeforeFiveMinutes() throws Exception {
        String label = "retry";
        var local = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        Object id = local.getAttribute(LoginSession.USER_ID);
        PendingLink pending = requestLink(label);
        assertUnlinked(local);
        var denied = mvc.perform(confirm(pending.ticket(), "wrong-password", true).session(pending.session()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("GOOGLE_PASSWORD_INVALID")).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(pending.session());
        assertUnlinked(local);

        time.advance(Duration.ofMinutes(5).minusSeconds(1));
        var retry = mvc.perform(confirm(pending.ticket(), PASSWORD, true).session(pending.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andReturn();
        Cookie remembered = retry.getResponse().getCookie(COOKIE);
        assertThat(remembered).isNotNull();
        assertThat(remembered.isHttpOnly()).isTrue();
        assertThat(remembered.getMaxAge()).isPositive();
        mvc.perform(get(ME).cookie(remembered)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
    }

    @Test
    void confirmationSharesThePasswordAttemptLimitWithLocalLogin() throws Exception {
        String label = "ticket-limit";
        var local = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        PendingLink pending = requestLink(label);
        for (int attempt = 0; attempt < LoginAttemptLimiter.EMAIL_LIMIT; attempt++) {
            mvc.perform(confirm(pending.ticket(), "wrong-password", false).session(pending.session()))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("GOOGLE_PASSWORD_INVALID"));
        }
        mvc.perform(confirm(pending.ticket(), PASSWORD, false).session(pending.session()))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email(label), PASSWORD)))
                .andExpect(status().isTooManyRequests());
        assertAnonymous(pending.session());
        assertUnlinked(local);
    }

    @Test
    void confirmationTicketExpiresAtFiveMinutes() throws Exception {
        String label = "ticket-expiry";
        var local = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        PendingLink pending = requestLink(label);
        time.advance(Duration.ofMinutes(5));
        expectExpiredTicket(pending.session(), pending.ticket());
        assertUnlinked(local);
    }

    @Test
    void confirmationRequiresBothTheIssuingSessionAndTheExactTicket() throws Exception {
        String label = "ticket-binding";
        var local = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        PendingLink pending = requestLink(label);
        expectExpiredTicket(new MockHttpSession(), pending.ticket());
        String ticket = pending.ticket();
        String altered = tampered(ticket);
        expectExpiredTicket(pending.session(), altered);
        assertUnlinked(local);
    }

    @Test
    void confirmationCannotReplaceAnExistingSessionOrRememberedAccount() throws Exception {
        String label = "ticket-owner";
        var local = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        PendingLink pending = requestLink(label);
        var login = completeSignup(requestSignup("other-owner"), true);
        var existing = (MockHttpSession) login.getRequest().getSession(false);
        Cookie remembered = login.getResponse().getCookie(COOKIE);
        assertThat(remembered).isNotNull();

        mvc.perform(confirm(pending.ticket(), PASSWORD, false).session(existing))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(confirm(pending.ticket(), PASSWORD, false).session(pending.session()).cookie(remembered))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(get(ME).session(existing)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email("other-owner")));
        mvc.perform(get(ME).cookie(remembered)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email("other-owner")));
        assertUnlinked(local);
    }

    @Test
    void untrustedSignatureForExistingEmailCannotStartConfirmation() throws Exception {
        String label = "forged-existing";
        var local = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        Challenge login = issue("login", null);
        String forged = signed(label, login.nonce(), time.unrelated);
        var denied = mvc.perform(submit(forged, true).session(login.session()))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.linkTicket").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist()).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(login.session());
        assertUnlinked(local);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 연결된 구글 계정으로 새로 로그인하면 원래 회원으로 들어온다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 이메일이 이미 가입돼 있어도 구글 로그인만으로는 그 계정에 붙지 않고(409,
    //   GOOGLE_LINK_REQUIRED), 설정에서 연결한 뒤에는 구글 로그인이 처음의 그 회원(같은 id)으로 이어져요.
    // [왜 이 테스트가 있나요] 이메일이 같다고 자동으로 붙여 주면, 남의 이메일로 구글 계정을 만들어
    //   기존 회원 계정을 가로채는 길이 열려요.
    // [따라가 보기] 1) 가입하고 연결 여부가 false 인지 봐요. 2) 연결 없이 구글 로그인하면 409 예요.
    //   3) 연결하면 status 가 true 예요. 4) 세션을 버리고 구글로 새로 로그인하면 같은 id 예요.
    @Test
    void linkedIdentityReturnsTheOriginalLocalUserIdOnFreshGoogleLogin() throws Exception {
        // 1단계. 테스트용 회원을 가입시키고, 계정 번호를 꺼내 둬요.
        String label = "linked";
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, email(label), "테스트");
        Object id = session.getAttribute(LoginSession.USER_ID);
        // status 주소는 이 회원이 구글과 연결됐는지 알려 줘요. 아직 연결 전이라 linked 는 false 예요.
        mvc.perform(get(BASE + "status").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(false));
        // 2단계. 같은 이메일이 있어도, 로그인 요청만으로는 가입된 계정에 연결되지 않아요.
        // 로그인용 번호를 받아요. 로그인 유지(true)로 신분증을 내요.
        Challenge beforeLink = issue("login", null);
        mvc.perform(submit(verified(label, beforeLink.nonce()), true).session(beforeLink.session()))
                // 409 와 오류 코드 GOOGLE_LINK_REQUIRED(먼저 연결이 필요해요)가 돌아와야 해요.
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GOOGLE_LINK_REQUIRED"));
        // 거절된 세션은 로그인되지 않은 상태예요.
        assertAnonymous(beforeLink.session());
        // 3단계. 가입한 계정으로 로그인한 세션에서 연결용 번호를 받고 연결해요. 204 예요.
        Challenge link = issue("link", session);
        mvc.perform(asSettings(session, link(verified(label, link.nonce()))))
                .andExpect(status().isNoContent());
        // 연결 뒤에는 status 의 linked 가 true 가 돼요.
        mvc.perform(get(BASE + "status").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(true));
        // 4단계. 세션을 끝내서(로그아웃한 것처럼) 로그인 상태를 지워요.
        session.invalidate();
        // 새 로그인용 번호를 받고, 구글 신분증으로 로그인해요. 이번에는 200 이고 id 가 처음 회원의 id 와 같아요.
        Challenge login = issue("login", null);
        var result = mvc.perform(submit(verified(label, login.nonce()), false).session(login.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andReturn();
        // 새로 만들어진 세션으로 /me 를 물어도 같은 회원이에요.
        mvc.perform(get(ME).session((MockHttpSession) result.getRequest().getSession(false)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 구글 로그인은 세션을 새로 바꾸고 "로그인 유지" 선택을 따른다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 구글 로그인에 성공하면 로그인 전 세션은 버려지고 새 세션이 생겨요.
    //   "이 기기에서 로그인 유지"를 켰을 때만 쪽지(PLANNER_REMEMBER)가 남고, 끄면 세션이 끝난 뒤
    //   로그인이 유지되지 않아요.
    // [왜 이 테스트가 있나요] 로그인 전 세션을 그대로 쓰면 남이 미리 알아 둔 번호표로 로그인 상태를
    //   빼앗을 수 있어요. 선택을 무시하면 공용 기기에 로그인이 남을 수 있어요.
    // [따라가 보기] 1) 번호를 받고 로그인해요. 2) 옛 세션이 무효가 되고 새 세션 번호가 달라요.
    //   3) 세션을 끝내요. 4) 켰으면 쪽지로 로그인되고, 껐으면 로그인되지 않아요.
    // @ParameterizedTest 와 @ValueSource: 아래 테스트를 true 와 false 두 번 돌려요. 값은 remember 에 들어가요.
    @ParameterizedTest
    // 이 줄은 위 이름표에 이어서 쓰는 값 목록이에요. 테스트가 두 번 돌아요.
    @ValueSource(booleans = {true, false})
    void googleLoginRotatesSessionAndHonorsRememberMe(boolean remember) throws Exception {
        // 1단계. 값에 따라 사람 이름(label)을 정해요. 두 번의 실행이 서로 다른 이메일을 쓰게 하려는 거예요.
        String label = remember ? "remember" : "session-only";
        Challenge initial = issue("login", null);
        var pending = requestSignup(label, initial.session(), verified(label, initial.nonce()), !remember);
        time.advance(Duration.ofMinutes(5).minusSeconds(1));
        var signup = completeSignup(pending, remember);
        assertSessionAndRememberMe(initial.session(), signup, email(label), remember);

        long count = users.count();
        Long id = users.findByEmail(email(label)).orElseThrow().getId();
        Challenge login = issue("login", null);
        var result = mvc.perform(submit(verified(label, login.nonce()), remember).session(login.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.email").value(email(label))).andReturn();
        assertSessionAndRememberMe(login.session(), result, email(label), remember);
        assertThat(users.count()).isEqualTo(count);
    }

    private void assertSessionAndRememberMe(MockHttpSession previous, MvcResult result, String expectedEmail, boolean remember) throws Exception {
        // 2단계. 로그인 뒤의 세션을 꺼내요.
        var loggedIn = (MockHttpSession) result.getRequest().getSession(false);
        // 새 세션이 있어야 해요.
        assertThat(loggedIn).isNotNull();
        // 로그인 전 세션은 무효(isInvalid)가 되어 버려졌어야 해요.
        assertThat(previous.isInvalid()).isTrue();
        // 새 세션의 번호(ID)는 옛 세션과 달라야 해요.
        assertThat(loggedIn.getId()).isNotEqualTo(previous.getId());
        // 새 세션으로 /me 를 물으면 그 이메일의 회원이 나와요.
        mvc.perform(get(ME).session(loggedIn)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(expectedEmail));
        // 3단계. 세션을 끝내요. 이제부터는 기기에 남은 쪽지만 남아요.
        loggedIn.invalidate();
        // 응답에 실린 로그인 유지 쪽지를 꺼내요.
        Cookie cookie = result.getResponse().getCookie(COOKIE);
        // 4단계. 켰을 때는 쪽지가 있어야 하고, 수명이 양수이며, 자바스크립트가 읽지 못하는 HttpOnly 여야 해요.
        if (remember) {
            assertThat(cookie).isNotNull();
            assertThat(cookie.getMaxAge()).isPositive();
            assertThat(cookie.isHttpOnly()).isTrue();
            // 세션이 없어도 이 쪽지만 내면 /me 가 같은 회원을 알아봐요. 이게 "이 기기에서 로그인 유지"예요.
            mvc.perform(get(ME).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(expectedEmail));
        // 껐을 때는 쪽지가 아예 없거나, 있더라도 수명이 0 으로 곧바로 지우라는 쪽지여야 해요.
        } else {
            if (cookie != null) assertThat(cookie.getMaxAge()).isZero();
            // 그리고 세션도 쪽지도 없이 /me 를 물으면 로그인되지 않은 상태(401)예요.
            assertAnonymous(null);
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 이미 로그인한 세션이나 기억된 계정은 구글 로그인으로 바뀌지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이미 로그인한 세션이나 기억 쪽지가 있는 상태에서 로그인용 번호를 요청하거나
    //   다른 구글 계정으로 로그인하면 409 와 코드 ACCOUNT_CHANGED 로 막혀요. 원래 계정은 그대로예요.
    // [왜 이 테스트가 있나요] 다른 탭에서 로그인이 바뀌어 화면과 서버의 계정이 어긋나면, 엉뚱한 계정에
    //   일정이 저장되는 사고가 나요.
    // [따라가 보기] 1) 한 계정으로 로그인하고 쪽지를 받아요. 2) 그 상태에서 번호를 요청하면 409 예요.
    //   3) 다른 구글 계정 신분증으로 로그인해도 409 예요. 4) 원래 계정은 그대로 로그인되어 있어요.
    @Test
    void googleLoginCannotReplaceAnExistingSessionOrRememberedAccount() throws Exception {
        // 1단계. 익명 상태로 시작해서 구글 로그인으로 한 계정에 들어가고, 기억 쪽지(remembered)를 받아요.
        String label = "current-owner";
        var first = completeSignup(requestSignup(label), true);
        // 응답에서 기억 쪽지를 꺼내요.
        Cookie remembered = first.getResponse().getCookie(COOKIE);
        // 로그인된 새 세션도 꺼내 둬요. 뒤에서 이 세션으로 다시 요청해요.
        var existing = (MockHttpSession) first.getRequest().getSession(false);
        // 쪽지가 실제로 발급됐는지 확인해요.
        assertThat(remembered).isNotNull();
        // 2단계. 이미 로그인한 세션으로 새 로그인용 번호를 요청하면 409, ACCOUNT_CHANGED 예요.
        mvc.perform(write("nonce", "{\"purpose\":\"login\"}").session(existing))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        // 세션 없이 쪽지만 들고 요청해도 서버는 쪽지로 로그인된 사람이라고 알아봐서 똑같이 409 예요.
        mvc.perform(write("nonce", "{\"purpose\":\"login\"}").cookie(remembered))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        // 다른 탭이 익명 상태에서 시작했더라도, 제출하기 전에 이미 로그인되어 있다면 계정 전환을 멈춰요.
        // 3단계. 익명 상태로 받은 번호(pending)에 다른 구글 계정(other-account)의 신분증을 만들어요.
        Challenge pending = issue("login", null);
        var other = verified("other-account", pending.nonce());
        // 그 신분증을 이미 로그인한 세션으로 내면 409 예요.
        mvc.perform(submit(other, false).session(existing))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        // 익명 세션이라도 이미 로그인된 쪽지를 같이 들고 내면 역시 409 예요.
        mvc.perform(submit(other, false).session(pending.session()).cookie(remembered))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        var otherSignup = requestSignup("signup-other-account");
        mvc.perform(signup(otherSignup.ticket(), false).session(existing))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(signup(otherSignup.ticket(), false).session(otherSignup.session()).cookie(remembered))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        assertThat(users.existsByEmail(email(otherSignup.label()))).isFalse();
        // 4단계. 원래 세션과 원래 쪽지 모두 처음 계정으로 계속 로그인되어 있어요.
        mvc.perform(get(ME).session(existing)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email(label)));
        mvc.perform(get(ME).cookie(remembered)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email(label)));
        // 다른 구글 계정의 회원은 만들어지지 않았어요.
        assertThat(users.existsByEmail(email("other-account"))).isFalse();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 믿을 수 없는 서명은 회원도, 로그인도, 기억 쪽지도 남기지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 서버가 믿지 않는 열쇠로 서명한 신분증은 401 이고, 기억 쪽지도 로그인도 새 회원도 없어요.
    // [왜 이 테스트가 있나요] 서명을 제대로 검사하지 않으면 누구나 신분증을 지어내서 아무 이메일로
    //   로그인할 수 있어요.
    // [따라가 보기] 1) 번호를 받고 회원 수를 세어 둬요. 2) 믿지 않는 열쇠로 서명한 신분증을 내요.
    //   3) 401 이고, 쪽지 없음, 로그인 안 됨, 회원 수 그대로예요.
    @Test
    void untrustedSignatureLeavesNoUserLoginOrRememberCookie() throws Exception {
        // 1단계. 로그인용 번호를 받아요.
        Challenge challenge = issue("login", null);
        // 지금 회원 수를 세어 둬요. 나중에 늘지 않았는지 비교하려고요.
        long before = users.count();
        // 2단계. 번호는 올바르지만 서버가 믿지 않는 열쇠(unrelated)로 서명한 신분증을 만들어요.
        String rejected = signed("rejected", challenge.nonce(), time.unrelated);
        // 로그인 유지를 켜고 내요. 401 이어야 해요.
        var result = mvc.perform(submit(rejected, true).session(challenge.session()))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.signupTicket").doesNotExist()).andReturn();
        // 쪽지가 없어야 해요.
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        // 3단계. 로그인되지 않은 상태인지 확인해요. 응답에서 세션을 꺼내고, 없으면 null 로 넘겨요.
        assertAnonymous((MockHttpSession) result.getRequest().getSession(false));
        // 회원 수가 처음과 같아야 해요.
        assertThat(users.count()).isEqualTo(before);
    }

    private MockHttpSession googleOnly(String label) throws Exception {
        return (MockHttpSession) completeSignup(requestSignup(label), false).getRequest().getSession(false);
    }

    private static MockHttpServletRequestBuilder googleCheck(String credential, String nonce) {
        return post("/api/reauth").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"credential":"%s","preparedNonce":"%s"}
                        """.formatted(credential, nonce));
    }

    private void rejectedGoogleCheck(MockHttpSession session, String credential, String nonce) throws Exception {
        mvc.perform(as(session, googleCheck(credential, nonce))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REAUTH_GOOGLE")).andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void settingsGoogleProofUsesSameSessionAndLinkedSubjectWithoutMail() throws Exception {
        String label = "settings-google";
        var session = googleOnly(label);
        var sessionId = session.getId();
        long count = users.count();
        mvc.perform(as(session, get("/api/reauth"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.googleClientId").value(CLIENT)).andExpect(jsonPath("$.mailAvailable").value(false));
        mvc.perform(as(session, get("/api/settings"))).andExpect(status().isForbidden());

        var one = issue("reauth", session).nonce();
        var two = issue("reauth", session).nonce();
        String token = signed(label, email("changed-google-email"), one, time.trusted);
        var result = mvc.perform(as(session, googleCheck(token, one))).andExpect(status().isOk())
                .andExpect(jsonPath("$.ttlMs").value(600000)).andReturn();
        String proof = JsonPath.read(result.getResponse().getContentAsString(), "$.token");
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        assertThat(session.getId()).isEqualTo(sessionId);
        assertThat(users.count()).isEqualTo(count);
        mvc.perform(as(session, get("/api/settings")).header("X-Settings-Proof", proof))
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.email").value(email(label)));
        rejectedGoogleCheck(session, token, one);
        mvc.perform(as(session, googleCheck(verified(label, two), two))).andExpect(status().isOk());
        time.advance(Duration.ofMinutes(10));
        mvc.perform(as(session, get("/api/settings")).header("X-Settings-Proof", proof)).andExpect(status().isForbidden());
    }

    @Test
    void settingsGoogleProofRejectsWrongSubjectSignatureNonceAndExpiredChallenge() throws Exception {
        String label = "settings-sub";
        var session = googleOnly(label);
        var first = issue("reauth", session).nonce();
        rejectedGoogleCheck(session, signed("unlinked", email(label), first, time.trusted), first);
        var second = issue("reauth", session).nonce();
        rejectedGoogleCheck(session, signed(label, second, time.unrelated), second);
        var third = issue("reauth", session).nonce();
        rejectedGoogleCheck(session, verified(label, issue("link", session).nonce()), third);
        var expired = issue("reauth", session).nonce();
        time.advance(Duration.ofMinutes(5));
        rejectedGoogleCheck(session, verified(label, expired), expired);
        mvc.perform(as(session, get("/api/settings"))).andExpect(status().isForbidden());
        mvc.perform(get(ME).session(session)).andExpect(jsonPath("$.email").value(email(label)));
    }

    @Test
    void settingsGoogleProofRejectsOtherSessionMissingHeadersAndUnlinkedMembers() throws Exception {
        String label = "settings-session";
        var session = googleOnly(label);
        String body = "{\"purpose\":\"reauth\"}";
        mvc.perform(write("nonce", body)).andExpect(status().isUnauthorized());
        mvc.perform(write("nonce", body).session(session)).andExpect(status().isConflict());
        mvc.perform(write("nonce", body).session(session).header(PAGE_USER, "-1")).andExpect(status().isConflict());
        var local = TestAccounts.signUpAndLogin(mvc, email("settings-unlinked"), "회원");
        mvc.perform(as(local, get("/api/reauth"))).andExpect(jsonPath("$.googleClientId").isEmpty());
        mvc.perform(as(local, write("nonce", body))).andExpect(status().isForbidden());

        var login = issue("login", null);
        var second = (MockHttpSession) mvc.perform(submit(verified(label, login.nonce()), false).session(login.session()))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
        var one = issue("reauth", session).nonce();
        var credential = verified(label, one);
        rejectedGoogleCheck(second, credential, one);
        mvc.perform(googleCheck(credential, one).session(session)).andExpect(status().isConflict());
        mvc.perform(as(session, googleCheck(credential, one))).andExpect(status().isOk());
    }

    @Test
    void settingsGoogleProofDoesNotSurvivePasswordChangeInTheSameSession() throws Exception {
        String label = "settings-version";
        var session = TestAccounts.signUpAndLogin(mvc, email(label), "회원");
        mvc.perform(asSettings(session, link(verified(label, issue("link", session).nonce()))))
                .andExpect(status().isNoContent());
        var old = issue("reauth", session).nonce();
        mvc.perform(asSettings(session, put("/api/settings/password")).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"%s","newPassword":"new-planner-password-123"}
                                """.formatted(PASSWORD)))
                .andExpect(status().isNoContent());
        rejectedGoogleCheck(session, verified(label, old), old);
        var next = issue("reauth", session).nonce();
        mvc.perform(as(session, googleCheck(verified(label, next), next))).andExpect(status().isOk());
    }

    @Test
    void settingsGoogleProofSharesFailureLimitWithOtherMethods() throws Exception {
        var session = googleOnly("settings-limit");
        for (int i = 0; i < 4; i++) {
            var nonce = issue("reauth", session).nonce();
            rejectedGoogleCheck(session, verified("another-google", nonce), nonce);
        }
        mvc.perform(as(session, post("/api/reauth")).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"wrong\"}"))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("REAUTH_LIMIT"));
        var last = issue("reauth", session).nonce();
        mvc.perform(as(session, googleCheck(verified("settings-limit", last), last))).andExpect(status().isTooManyRequests());
    }

    private record PairUsers(String label, MockHttpSession google, MockHttpSession local) {
        String alternateEmail() { return email(label + "-local"); }
    }

    private PairUsers existingUsers(String label) throws Exception {
        var google = completeSignup(requestSignup(label), false);
        var local = TestAccounts.signUpAndLogin(mvc, email(label + "-local"), "기존회원");
        var session = (MockHttpSession) google.getRequest().getSession(false);
        reauthGoogle(session, email(label));
        return new PairUsers(label, session, local);
    }

    private void reauthGoogle(MockHttpSession session, String address) throws Exception {
        when(mailer.isAvailable()).thenReturn(true);
        mvc.perform(as(session, post("/api/reauth/email").header(HEADER, "fetch")))
                .andExpect(status().isNoContent());
        var code = ArgumentCaptor.forClass(String.class);
        verify(mailer, atLeastOnce()).sendSettingsReauth(eq(address), code.capture());
        googleProofs.put(session, TestAccounts.settingsHeaders(mvc, session, Map.of("code", code.getValue())));
    }

    private MockHttpServletRequestBuilder asSettings(MockHttpSession session, MockHttpServletRequestBuilder request)
            throws Exception {
        var headers = googleProofs.get(session);
        return request.session(session).headers(headers != null ? headers : TestAccounts.settingsHeaders(mvc, session));
    }

    private static MockHttpServletRequestBuilder as(MockHttpSession session, MockHttpServletRequestBuilder request) {
        return request.session(session).header(PAGE_USER, session.getAttribute(LoginSession.USER_ID));
    }

    private static MockHttpServletRequestBuilder pair(String credential, String email, String password) {
        return write("pair", """
                {"credential":"%s","email":"%s","password":"%s","rememberMe":true}
                """.formatted(credential, email, password));
    }

    private String pairCredential(MockHttpSession session, String label) throws Exception {
        return verified(label, issue("pair", session).nonce());
    }

    private MockHttpSession createPair(PairUsers accounts, MockHttpSession current) throws Exception {
        Object id = accounts.local().getAttribute(LoginSession.USER_ID);
        var request = pair(pairCredential(current, accounts.label()), accounts.alternateEmail(), PASSWORD);
        var result = mvc.perform(asSettings(current, request)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.email").value(accounts.alternateEmail())).andReturn();
        var next = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(current.isInvalid()).isTrue();
        assertThat(next.getId()).isNotEqualTo(current.getId());
        mvc.perform(get(ME).session(next)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        return next;
    }

    private long assertPair(MockHttpSession session, String role, String otherEmail) throws Exception {
        var result = mvc.perform(as(session, get(BASE + "pair"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(true)).andExpect(jsonPath("$.role").value(role))
                .andExpect(jsonPath("$.otherEmail").value(otherEmail)).andExpect(jsonPath("$.pairId").isNumber()).andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.pairId");
        return id.longValue();
    }

    private static MockHttpServletRequestBuilder unpair(long id) {
        return write("unpair", "{\"pairId\":" + id + "}");
    }

    private record PendingChoice(MockHttpSession session, String ticket) {}

    private PendingChoice requestChoice(PairUsers accounts) throws Exception {
        var login = issue("login", null);
        var result = mvc.perform(submit(verified(accounts.label(), login.nonce()), true).session(login.session()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("GOOGLE_ACCOUNT_CHOICE"))
                .andExpect(jsonPath("$.email").value(email(accounts.label())))
                .andExpect(jsonPath("$.alternateEmail").value(accounts.alternateEmail()))
                .andExpect(jsonPath("$.choiceTicket").isNotEmpty()).andReturn();
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(login.session());
        return new PendingChoice(login.session(), JsonPath.read(result.getResponse().getContentAsString(), "$.choiceTicket"));
    }

    private static MockHttpServletRequestBuilder choose(String ticket, String account, boolean remember) {
        return write("choose", """
                {"choiceTicket":"%s","account":"%s","rememberMe":%s}
                """.formatted(ticket, account, remember));
    }

    private void assertChoiceDenied(MockHttpSession session, String ticket) throws Exception {
        var result = mvc.perform(choose(ticket, "alternate", true).session(session)).andExpect(status().isConflict()).andReturn();
        assertThat(result.getResponse().getCookie(COOKIE)).isNull();
        assertAnonymous(session);
    }

    private MvcResult chooseAccount(PairUsers accounts, String role, Object id, boolean remember) throws Exception {
        var pending = requestChoice(accounts);
        var result = mvc.perform(choose(pending.ticket(), role, remember).session(pending.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andReturn();
        assertThat(pending.session().isInvalid()).isTrue();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        mvc.perform(get(ME).session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        assertChoiceDenied(new MockHttpSession(), pending.ticket());
        return result;
    }

    @Test
    void pairingKeepsBothUserIdsAndPrivateCalendarsSeparateAndUnpairRevokesAlternateAccess() throws Exception {
        var accounts = existingUsers("pair-calendars");
        var stranger = TestAccounts.signUpAndLogin(mvc, email("pair-unrelated"), "다른회원");
        Object googleId = accounts.google().getAttribute(LoginSession.USER_ID);
        Object localId = accounts.local().getAttribute(LoginSession.USER_ID);
        assertThat(googleId).isNotEqualTo(localId);
        long count = users.count();
        mvc.perform(post("/api/schedules").session(accounts.local()).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"date":"2030-01-15","startTime":"09:00","title":"나만 보는 일정","privateToMe":true}
                                """))
                .andExpect(status().isCreated());

        var switched = createPair(accounts, accounts.google());
        long pairId = assertPair(switched, "alternate", email(accounts.label()));
        time.advance(Duration.ofMinutes(1));
        var primary = chooseAccount(accounts, "primary", googleId, false);
        assertThat(primary.getResponse().getCookie(COOKIE)).isNull();
        var google = (MockHttpSession) primary.getRequest().getSession(false);
        reauthGoogle(google, email(accounts.label()));
        assertThat(assertPair(google, "primary", accounts.alternateEmail())).isEqualTo(pairId);
        mvc.perform(get("/api/calendar").session(google).param("month", "2030-01"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.schedules.length()").value(0));
        var alternate = chooseAccount(accounts, "alternate", localId, true);
        var local = (MockHttpSession) alternate.getRequest().getSession(false);
        var cookie = alternate.getResponse().getCookie(COOKIE);
        assertThat(cookie).isNotNull();
        mvc.perform(get(ME).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(localId));
        mvc.perform(get("/api/calendar").session(local).param("month", "2030-01"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.schedules.length()").value(1))
                .andExpect(jsonPath("$.schedules[0].title").value("나만 보는 일정"));

        mvc.perform(asSettings(stranger, unpair(pairId))).andExpect(status().isConflict());
        assertThat(assertPair(google, "primary", accounts.alternateEmail())).isEqualTo(pairId);
        var stale = requestChoice(accounts);
        mvc.perform(asSettings(google, unpair(pairId + 1))).andExpect(status().isConflict());
        mvc.perform(asSettings(google, unpair(pairId))).andExpect(status().isNoContent());
        mvc.perform(as(google, get(BASE + "pair"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.linked").value(false)).andExpect(jsonPath("$.otherEmail").doesNotExist());
        assertChoiceDenied(stale.session(), stale.ticket());
        assertAnonymous(accounts.local());
        assertAnonymous(switched);
        assertAnonymous(local);
        mvc.perform(get(ME).cookie(cookie)).andExpect(status().isUnauthorized());
        var login = issue("login", null);
        mvc.perform(submit(verified(accounts.label(), login.nonce()), false).session(login.session()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(googleId));
        assertThat(users.count()).isEqualTo(count);
    }

    @Test
    void pairingRequiresLoginAndMatchingPageAccountForEveryOperation() throws Exception {
        var local = TestAccounts.signUpAndLogin(mvc, email("pair-headers"), "기존회원");
        for (var request : new MockHttpServletRequestBuilder[]{write("nonce", "{\"purpose\":\"pair\"}"),
                get(BASE + "pair"), pair("unverified", email("pair-headers"), PASSWORD), unpair(1)}) {
            mvc.perform(request).andExpect(status().isUnauthorized());
            mvc.perform(request.session(local)).andExpect(status().isConflict());
            mvc.perform(request.header(PAGE_USER, -1)).andExpect(status().isConflict());
        }
    }

    @Test
    void localMemberCanPairButCannotReuseOrTransferTheChoice() throws Exception {
        var accounts = existingUsers("pair-choice");
        var local = createPair(accounts, accounts.local());
        var duplicate = pair(pairCredential(local, accounts.label()), accounts.alternateEmail(), PASSWORD);
        mvc.perform(asSettings(local, duplicate)).andExpect(status().isConflict());
        var pending = requestChoice(accounts);
        assertChoiceDenied(new MockHttpSession(), pending.ticket());
        String ticket = pending.ticket();
        assertChoiceDenied(pending.session(), tampered(ticket));
        var expired = requestChoice(accounts);
        time.advance(Duration.ofMinutes(5));
        assertChoiceDenied(expired.session(), expired.ticket());
        var wrongPurpose = requestChoice(accounts);
        expectExpiredTicket(wrongPurpose.session(), wrongPurpose.ticket());
        var invalid = requestChoice(accounts);
        mvc.perform(choose(invalid.ticket(), "unknown", true).session(invalid.session())).andExpect(status().isConflict());
        assertAnonymous(invalid.session());
        long pairId = assertPair(local, "alternate", email(accounts.label()));
        mvc.perform(asSettings(local, unpair(pairId))).andExpect(status().isNoContent());
        assertAnonymous(local);
    }

    @Test
    void pairRequiresTwoExistingDistinctMembersAndOneOfTheirSessions() throws Exception {
        var accounts = existingUsers("pair-members");
        var third = TestAccounts.signUpAndLogin(mvc, email("pair-third"), "제삼자");
        var google = accounts.google();
        var local = accounts.local();
        long count = users.count();
        mvc.perform(asSettings(google, pair(pairCredential(google, accounts.label()), email("pair-missing"), PASSWORD)))
                .andExpect(status().isUnauthorized());
        mvc.perform(asSettings(local, pair(pairCredential(local, "pair-unregistered"), accounts.alternateEmail(), PASSWORD)))
                .andExpect(status().isConflict());
        mvc.perform(asSettings(third, pair(pairCredential(third, accounts.label()), accounts.alternateEmail(), PASSWORD)))
                .andExpect(status().isConflict());
        var linkChallenge = issue("link", third);
        mvc.perform(asSettings(third, link(verified("pair-third", linkChallenge.nonce())))).andExpect(status().isNoContent());
        mvc.perform(asSettings(third, pair(pairCredential(third, "pair-third"), email("pair-third"), PASSWORD)))
                .andExpect(status().isConflict());
        for (var session : new MockHttpSession[]{google, local, third}) {
            mvc.perform(as(session, get(BASE + "pair"))).andExpect(status().isOk()).andExpect(jsonPath("$.linked").value(false));
        }
        assertThat(users.count()).isEqualTo(count);
    }

    @Test
    void passwordAttemptsAreSharedByPairingAndEmailLogin() throws Exception {
        var accounts = existingUsers("pair-limit");
        var google = accounts.google();
        for (int i = 0; i < LoginAttemptLimiter.EMAIL_LIMIT; i++) {
            mvc.perform(asSettings(google, pair(pairCredential(google, accounts.label()), accounts.alternateEmail(), "wrong-password")))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("GOOGLE_PASSWORD_INVALID"));
        }
        mvc.perform(asSettings(google, pair(pairCredential(google, accounts.label()), accounts.alternateEmail(), PASSWORD)))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(accounts.alternateEmail(), PASSWORD)))
                .andExpect(status().isTooManyRequests());
        mvc.perform(as(google, get(BASE + "pair"))).andExpect(status().isOk()).andExpect(jsonPath("$.linked").value(false));
    }

    @Test
    void stalePairTabDoesNotInvalidateTheLatestGoogleConfirmation() throws Exception {
        var accounts = existingUsers("pair-two-tabs");
        var current = accounts.google();
        String stale = pairCredential(current, accounts.label());
        String latest = pairCredential(current, accounts.label());
        mvc.perform(asSettings(current, pair(stale, accounts.alternateEmail(), PASSWORD)))
                .andExpect(status().isUnauthorized());
        mvc.perform(as(current, get(BASE + "pair"))).andExpect(status().isOk()).andExpect(jsonPath("$.linked").value(false));
        var result = mvc.perform(asSettings(current, pair(latest, accounts.alternateEmail(), PASSWORD)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(accounts.local().getAttribute(LoginSession.USER_ID)))
                .andReturn();
        assertPair((MockHttpSession) result.getRequest().getSession(false), "alternate", email(accounts.label()));
    }

    @Test
    void pairProofMustBeTrustedSingleUseAndBoundToItsPurposeAndSession() throws Exception {
        var accounts = existingUsers("pair-proof");
        var google = accounts.google();
        String label = accounts.label();
        String target = accounts.alternateEmail();
        String wrongKey = signed(label, issue("pair", google).nonce(), time.unrelated);
        mvc.perform(asSettings(google, pair(wrongKey, target, PASSWORD))).andExpect(status().isUnauthorized());
        String credential = pairCredential(google, label);
        var denied = mvc.perform(asSettings(google, pair(credential, target, "wrong-password")))
                .andExpect(status().isUnauthorized()).andReturn();
        assertThat(denied.getResponse().getCookie(COOKIE)).isNull();
        mvc.perform(asSettings(google, pair(credential, target, PASSWORD))).andExpect(status().isUnauthorized());
        String otherSession = pairCredential(accounts.local(), label);
        issue("pair", google);
        mvc.perform(asSettings(google, pair(otherSession, target, PASSWORD))).andExpect(status().isUnauthorized());
        var forLink = verified(label, issue("link", google).nonce());
        mvc.perform(asSettings(google, pair(forLink, target, PASSWORD))).andExpect(status().isUnauthorized());
        mvc.perform(asSettings(google, link(pairCredential(google, label)))).andExpect(status().isUnauthorized());
        String expired = pairCredential(google, label);
        time.advance(Duration.ofMinutes(5));
        mvc.perform(asSettings(google, pair(expired, target, PASSWORD))).andExpect(status().isUnauthorized());
        mvc.perform(as(google, get(BASE + "pair"))).andExpect(status().isOk()).andExpect(jsonPath("$.linked").value(false));
        mvc.perform(get(ME).session(google)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email(label)));
    }

    private String prepareTab(MockHttpSession session) throws Exception {
        var response = mvc.perform(write("nonce", "{\"purpose\":\"login\",\"prepare\":true}").session(session))
                .andExpect(status().isOk()).andReturn().getResponse();
        return JsonPath.read(response.getContentAsString(), "$.nonce");
    }

    private MockHttpServletRequestBuilder selectTab(MockHttpSession session, String nonce, String credential) {
        return write("login", "{\"credential\":\"" + credential + "\",\"preparedNonce\":\"" + nonce
                + "\",\"rememberMe\":false}").session(session);
    }

    @Test
    void preparingAnotherTabDoesNotConsumeTheFirstButtonOrPendingSignup() throws Exception {
        var session = new MockHttpSession();
        String a = prepareTab(session);
        String b = prepareTab(session);
        assertThat(a).isNotEqualTo(b);
        String proof = verified("prepared-tabs", a);
        mvc.perform(selectTab(new MockHttpSession(), a, proof)).andExpect(status().isUnauthorized());
        var response = mvc.perform(selectTab(session, a, proof)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GOOGLE_SIGNUP_REQUIRED")).andReturn().getResponse();
        String ticket = JsonPath.read(response.getContentAsString(), "$.signupTicket");
        prepareTab(session);
        assertThat(nonces.pending(session, ticket)).isNotNull();
        mvc.perform(selectTab(session, a, proof)).andExpect(status().isUnauthorized());
        mvc.perform(selectTab(session, b, proof)).andExpect(status().isUnauthorized());
        assertAnonymous(session);
    }

    @Test
    void preparedButtonsAreBoundedAndExpireAtFiveMinutes() throws Exception {
        var session = new MockHttpSession();
        String first = prepareTab(session);
        for (int i = 0; i < 8; i++) prepareTab(session);
        mvc.perform(selectTab(session, first, verified("evicted", first))).andExpect(status().isUnauthorized());
        String last = prepareTab(session);
        time.advance(Duration.ofMinutes(5));
        mvc.perform(selectTab(session, last, verified("expired-button", last))).andExpect(status().isUnauthorized());
        assertAnonymous(session);
    }
}
