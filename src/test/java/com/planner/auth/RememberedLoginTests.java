// ====================================================================================
// 이 파일 한눈에 보기: RememberedLoginTests.java
// ====================================================================================
// [한마디로]
// "이 기기에서 로그인 유지"를 체크하고 로그인한 사람이, 사이트를 오래 안 쓰다 돌아와도 다시
// 로그인하지 않아도 되는지 확인하는 테스트 모음이에요.
// 식당으로 치면, 단골손님이 가게를 나갔다 몇 달 뒤에 와도 회원 쪽지만 보여 주면 입구 직원이
// 알아보는지, 그리고 쪽지를 잃어버리거나 비밀번호를 바꾼 뒤에는 옛 쪽지가 안 통하는지
// 미리 점검하는 거예요.
//
// [왜 필요한가요]
// 로그인 유지는 편리함과 보안이 부딪히는 기능이에요. 너무 느슨하면 남이 훔친 쪽지로 들어올 수
// 있고, 너무 빡빡하면 유지가 안 돼요. 이 테스트가 없으면 코드를 고치다가 둘 중 하나가
// 조용히 깨져도 아무도 몰라요.
//
// [사이트에서 언제 실행되나요]
// 사이트에서는 실행되지 않고, 개발자가 테스트를 돌릴 때만 실행돼요.
// 로그인 화면의 "이 기기에서 로그인 유지" 체크 상자(frontend/src/LoginForm.tsx, 처음부터 체크돼
// 있어요)가 서버에 보내는 rememberMe 값이 이 테스트의 주인공이에요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 유지 쿠키(PLANNER_REMEMBER)가 있으면 30분 넘게 쉬어도, 91일 뒤에도 같은 계정으로 돌아와요.
// - 쿠키에는 안전 표시가 붙고, DB 에는 쿠키 원본 대신 지문(해시)만 저장돼요.
// - 사이트를 쓸 때마다 유지 기간이 늘어나요. 배경에서 몰래 도는 요청은 늘리지 못해요.
// - 유지를 끄고 로그인하면 쓰던 쿠키가 지워지고, 로그아웃과 비밀번호 변경도 쿠키를 무효로 만들어요.
// - 틀린 쿠키, 기한이 지난 쿠키, 다른 계정의 쿠키로는 로그인되지 않아요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 테스트 → AuthController(가입, 로그인, 내 정보, 로그아웃) → SessionIssuer →
// PersistentLoginService(유지 쿠키를 만들고 검사) → PersistentLoginRepository(DB 의
// persistent_logins 표). 요청마다 문지기인 LoginCheckInterceptor 와 LoginActivityInterceptor 가
// 먼저 쿠키를 살펴봐요.
//
// [이 파일에 나오는 낯선 말]
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
//   보통 30분 동안 아무것도 안 하면 풀려요.
// - 해시(hash): 원래 값으로 되돌릴 수 없게 바꾼 값이에요. 여기서는 쿠키 값을 이렇게 바꿔서 저장해요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - 시계(Clock): "지금 몇 시"를 알려 주는 도구예요. 테스트에서는 가짜 시계로 바꿔서 시간을 건너뛰어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/auth 폴더(패키지)에 있는 테스트예요. auth 는 가입과 로그인 관련 코드를
// 모아 둔 폴더이고, 테스트 파일은 src/test/java 아래에 같은 폴더 이름으로 놓여요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - static import: HEADER, get, post, status 처럼 이름만 적어도 쓸 수 있게 미리 가져오는 방식이에요.
// - Clock, Duration, Instant, InstantSource: 시계, 시간의 길이, 한 시점을 다루는 자바 기본 도구
// - MessageDigest, HexFormat: 값을 지문(SHA-256 해시)으로 바꾸고 글자로 적는 자바 기본 도구
// - JdbcTemplate: DB 에 SQL 을 직접 보내 보는 도구 (테스트에서 표를 들여다볼 때 써요)
// - JsonPath: JSON 글자에서 원하는 칸의 값을 꺼내는 도구
// - Cookie: 쿠키 한 장을 나타내는 클래스
import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.HexFormat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.config.LoginCheckInterceptor;
import com.planner.config.TimeConfig;

import jakarta.servlet.http.Cookie;

// 이 테스트 클래스 위의 이름표 세 개예요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요. 괄호 안의 properties 는
//   테스트 동안만 쓸 설정이에요. cookie.secure=true 는 "로그인 쿠키는 안전한 연결(https)로만
//   주고받는다"는 운영 서버의 설정을 그대로 흉내 내요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
// 이 파일은 외부 서버에 기대지 않고, 실제로 시간이 흐르기를 기다리지도 않아요. 브라우저가 세션을
// 잃어버린 뒤 돌려보내는 쿠키만으로 "다시 로그인 없이 들어오는지"를 확인해요.
@SpringBootTest(properties = "server.servlet.session.cookie.secure=true")
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class RememberedLoginTests {

    // REMEMBER: 유지 쿠키의 이름이에요. 서버의 PersistentLoginService 가 쓰는 이름과 같아야 해요.
    private static final String REMEMBER = "PLANNER_REMEMBER";
    // ME: "지금 로그인한 사람이 누구냐"고 묻는 주소예요. 로그인 상태를 확인하는 용도로 자주 써요.
    private static final String ME = "/api/auth/me";
    // 유지 쿠키의 수명이에요. 400일은 브라우저가 쿠키를 저장할 수 있는 최대 기간이에요.
    // 서버가 "기한이 지났다"고 판단하는 시계도 이 기간을 똑같이 따라야 해요.
    private static final Duration COOKIE_LIFETIME = Duration.ofDays(400);

    // 테스트용 가짜 시계를 만들어 스프링에 끼워 넣는 안쪽 클래스예요.
    // 진짜 시계는 지금 시각을 알려 주지만, 이 시계는 우리가 advance 로 밀어 준 만큼만 흘러요.
    // 그래서 "91일 뒤"를 확인하려고 91일을 기다릴 필요가 없어요.
    // @TestConfiguration: "테스트에서만 쓰는 설정 클래스"라는 이름표예요.
    @TestConfiguration(proxyBeanMethods = false)
    static class TimeFixture {
        // now: 가짜 시계가 가리키는 지금 시각이에요. 2030년 1월 1일 0시(세계 표준시)에서 시작해요.
        private Instant now = Instant.parse("2030-01-01T00:00:00Z");

        // @Bean: 이 메서드가 돌려주는 시계를 스프링이 보관해 달라는 이름표예요.
        // @Primary: 진짜 시계(TimeConfig 의 clock)와 겹칠 때 "이쪽을 먼저 써 달라"는 이름표예요.
        // 그래서 서버 코드 전체가 이 가짜 시계를 쓰게 돼요.
        @Bean @Primary
        Clock testClock() {
            // 람다(() -> now)는 "물어볼 때마다 now 를 알려 줘"라는 짧은 메서드예요.
            // 거기에 한국 시간대(TimeConfig.ZONE)를 붙여서 시계로 만들어 돌려줘요.
            return ((InstantSource) () -> now).withZone(TimeConfig.ZONE);
        }

        // 가짜 시계를 주어진 시간만큼 앞으로 보내요. 테스트 안에서 "시간이 흘렀다"를 흉내 낼 때 써요.
        void advance(Duration duration) {
            now = now.plus(duration);
        }
    }

    // 아래 세 줄은 스프링이 테스트 객체를 만들면서 넣어 주는 도구예요(@Autowired).
    // - mvc: 가짜 요청을 보내는 도구
    // - time: 위의 가짜 시계 조종기
    // - jdbc: DB 표를 직접 들여다보거나 고쳐 볼 때 쓰는 도구
    @Autowired private MockMvc mvc;
    @Autowired private TimeFixture time;
    @Autowired private JdbcTemplate jdbc;

    // 도우미: 테스트용 회원을 한 명 가입시키고 그 이메일을 돌려줘요.
    // name 을 바꿔 부르면 이메일이 달라져서 테스트끼리 회원이 겹치지 않아요.
    private String signUp(String name) throws Exception {
        // 이메일을 "remember-이름@example.com" 모양으로 만들어요.
        String email = "remember-" + name + "@example.com";
        // 가입 요청(POST /api/auth/signup)을 보내요. HEADER 는 "화면에서 온 요청"이라는 표시예요.
        // 본문은 JSON 양식이에요. 비밀번호는 TestAccounts 에 정해 둔 값을 써요.
        // 201(새로 만들었어요)이 와야 가입이 된 거예요.
        mvc.perform(post("/api/auth/signup").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"nickname\":\"로그인\"}"))
                .andExpect(status().isCreated());
        return email;
    }

    // 도우미: 로그인 요청을 보내고 결과(MvcResult)를 돌려줘요.
    // - remember: true 면 "유지 켬", false 면 "유지 끔", null 이면 rememberMe 칸을 아예 안 보내요
    //   (이 기능이 생기기 전의 옛 화면처럼).
    // - existing: 이미 브라우저가 들고 있던 쿠키가 있으면 같이 보내요.
    private MvcResult login(String email, Boolean remember, Cookie... existing) throws Exception {
        // remember 값에 따라 JSON 에 덧붙일 조각을 만들어요. null 이면 빈 글자예요.
        String choice = remember == null ? "" : ",\"rememberMe\":" + remember;
        // 로그인 요청(POST /api/auth/login)을 만들어요. secure(true)는 "안전한 연결로 왔다"는 뜻이에요.
        MockHttpServletRequestBuilder request = post("/api/auth/login").secure(true).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"" + choice + "}");
        // 들고 있던 쿠키가 있으면 요청에 얹어요.
        if (existing.length > 0) {
            request.cookie(existing);
        }
        // 요청을 보내고 200(잘 됐어요)이 오는지 확인한 뒤 결과를 돌려줘요.
        return mvc.perform(request).andExpect(status().isOk()).andReturn();
    }

    // 도우미: 응답에서 유지 쿠키를 꺼내 "제대로 발급됐는지" 확인하고 그 쿠키를 돌려줘요.
    // 쿠키가 있고, 값이 비어 있지 않고, 수명이 400일이어야 통과해요.
    private Cookie issued(MvcResult result) {
        Cookie cookie = result.getResponse().getCookie(REMEMBER);
        assertThat(cookie).isNotNull();
        assertThat(cookie.getValue()).isNotBlank();
        // 초 단위 수명이 400일을 초로 바꾼 값과 같은지 봐요. toIntExact 는 int 범위를 넘으면 오류를 내요.
        assertThat(cookie.getMaxAge()).isEqualTo(Math.toIntExact(COOKIE_LIFETIME.toSeconds()));
        return cookie;
    }

    // 도우미: 로그인 결과에서 세션(서버가 기억하는 번호표 보관함)을 꺼내요. 없으면 테스트가 실패해요.
    private MockHttpSession session(MvcResult result) {
        // getSession(false)는 "있으면 주고, 없으면 새로 만들지 말고 null 을 줘"라는 뜻이에요.
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return session;
    }

    // 도우미: 이 쿠키로는 들어갈 수 없다는 것을 확인해요.
    // 쿠키만 들고 내 정보를 물었을 때 401(로그인이 필요해요)이 오고, 서버가 새 세션도
    // 만들어 주지 않아야 해요.
    private void denied(Cookie cookie) throws Exception {
        MvcResult result = mvc.perform(get(ME).cookie(cookie)).andExpect(status().isUnauthorized()).andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 30분 넘게 쉬어도 유지 쿠키만 있으면 돌아올 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 유지를 켜고 로그인하면 안전 표시가 붙은 쿠키가 나가고, DB 에는 그 쿠키의
    //   지문만 남아요. 세션이 풀린 31분 뒤에도 쿠키만 보내면 같은 회원으로 새 세션이 열려요.
    // [왜 이 테스트가 있나요] 쿠키 표시가 빠지면 훔치기 쉬워지고, DB 에 원본이 남으면 DB 가
    //   새어 나갈 때 그대로 로그인에 쓰일 수 있어요. 둘 다 눈에 안 띄는 실수라서 확인해 둬요.
    // [따라가 보기]
    //   1) 가입하고 유지를 켜서 로그인해요. 2) 쿠키의 안전 표시와 DB 지문을 확인해요.
    //   3) 세션을 없애고 31분을 건너뛰어요. 4) 쿠키 없이는 401, 쿠키가 있으면 200 이에요.
    @Test
    void returningAfterThirtyMinutesNeedsOnlyThePersistentCookie() throws Exception {
        // 1단계. 준비. 가입하고, 유지를 켠 채 로그인하고, 발급된 쿠키를 받아 둬요.
        String email = signUp("return");
        MvcResult login = login(email, true);
        Cookie cookie = issued(login);
        // 2단계. 쿠키의 안전 표시를 확인해요.
        // - HttpOnly: 화면의 자바스크립트가 쿠키를 읽지 못해요.
        // - Secure: 안전한 연결(https)로만 보내요.
        // - Path /api: /api 로 시작하는 요청에만 따라가요.
        // - SameSite=Lax: 다른 사이트에서 날아온 요청에는 대체로 쿠키를 붙이지 않아요.
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getSecure()).isTrue();
        assertThat(cookie.getPath()).isEqualTo("/api");
        assertThat(cookie.getAttribute("SameSite")).isEqualToIgnoringCase("Lax");
        // 서버를 껐다 켜도 남는 저장소(DB)에 원본 대신 지문이 기록됐는지도 확인해요.
        // 먼저 로그인 응답의 JSON 에서 회원 번호(id)를 꺼내요.
        Number id = JsonPath.read(login.getResponse().getContentAsString(), "$.id");
        // 쿠키 값을 SHA-256 으로 지문으로 바꾸고 16진수 글자로 적어요. 서버가 하는 계산을 똑같이 해 보는 거예요.
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(cookie.getValue().getBytes(StandardCharsets.US_ASCII)));
        // persistent_logins 표에서 이 회원의 token_hash 를 직접 읽어서, 방금 계산한 지문과 같은지 봐요.
        assertThat(jdbc.queryForObject("select token_hash from persistent_logins where user_id = ?", String.class, id))
                .isEqualTo(hash);
        // 3단계. 브라우저가 세션을 잃은 상황을 만들어요. 세션을 무효로 하고, 가짜 시계를 31분 보내요.
        // 세션은 30분 쉬면 풀리니까 이제 세션만으로는 들어갈 수 없어요.
        MockHttpSession old = session(login);
        old.invalidate();

        time.advance(Duration.ofMinutes(31));
        // 4단계. 쿠키 없이 물으면 401 이에요. 쿠키를 같이 보내면 200 과 내 이메일이 돌아와요.
        // (jsonPath("$.email")은 응답 JSON 의 email 칸 값을 가리켜요.)
        mvc.perform(get(ME)).andExpect(status().isUnauthorized());
        MvcResult restored = mvc.perform(get(ME).cookie(cookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email)).andReturn();
        // 새로 열린 세션은 옛 세션과 다른 번호표여야 해요.
        assertThat(session(restored).getId()).isNotEqualTo(old.getId());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 91일 만에 처음 다시 열어도 올바른 계정으로 돌아온다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 쿠키를 처음 받은 뒤 91일 동안 사이트를 한 번도 안 열었어도, 그 쿠키로 같은
    //   계정에 다시 들어오고, 그때 새 유지 쿠키도 받아요.
    // [왜 이 테스트가 있나요] 예전에는 유지 기한이 90일이었어요. "쓰는 동안 기한이 늘어난다"에만
    //   기대면, 한동안 안 연 사람이 돌아왔을 때 로그인이 풀려 버리는 실수를 놓쳐요.
    // [따라가 보기] 1) 로그인해서 쿠키를 받아요. 2) 세션을 없애고 91일을 건너뛰어요.
    //   3) 쿠키 없이는 401, 쿠키가 있으면 200 이고 새 쿠키가 또 나와요.
    @Test
    void firstForegroundReopenAfterNinetyOneDaysRestoresTheRightAccount() throws Exception {
        // 준비. 가입하고 유지를 켜서 로그인한 뒤, 발급된 쿠키를 original 로 받아 둬요.
        String email = signUp("day-91");
        MvcResult login = login(email, true);
        Cookie original = issued(login);
        // 브라우저가 세션을 잃은 상황을 만들려고 세션을 무효로 해요.
        MockHttpSession old = session(login);
        old.invalidate();

        // 창을 닫아 둔 동안에는 상태를 확인하는 요청이나 기한을 늘리는 요청이 한 번도 없었어요.
        // 남은 것은 처음 로그인할 때 받은 쿠키뿐이에요.
        time.advance(Duration.ofDays(91));
        mvc.perform(get(ME)).andExpect(status().isUnauthorized());
        MvcResult reopened = mvc.perform(get(ME).cookie(original)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email)).andReturn();
        // 새 세션이 열렸고, 응답에 기한이 새로 늘어난 유지 쿠키(수명 400일)가 다시 실려 있어요.
        assertThat(session(reopened).getId()).isNotEqualTo(old.getId());
        issued(reopened);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 옛 버전(90일)이 발급한 로그인 중 아직 살아 있는 것만 400일로 늘어난다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 90일 기한으로 DB 에 적혀 있던 옛 로그인은, 아직 기한 안(89일째)이면 이어서 쓰고
    //   400일로 늘려요. 기한이 지난 뒤(91일째)에는 쿠키가 와도 거부해요.
    // [왜 이 테스트가 있나요] 새 버전을 배포했다는 이유만으로 이미 기한이 끝난 옛 로그인이
    //   되살아나면 안 돼요. 그 경계를 지키는지 확인해요.
    // [따라가 보기] 1) 로그인하고 DB 의 기한을 90일 뒤로 되돌려 써요. 2) 89일 또는 91일을 건너뛰어요.
    //   3) 91일이면 401 에서 끝, 89일이면 200 과 새 쿠키가 오고 이틀 뒤에도 그 새 쿠키가 통해요.
    // (문법) @ParameterizedTest 와 @ValueSource 는 "같은 테스트를 값만 바꿔서 여러 번 돌려라"는
    //   이름표예요. 여기서는 reopenDay 가 89 일 때와 91 일 때 두 번 돌아요.
    @ParameterizedTest
    @ValueSource(ints = {89, 91})
    void onlyStillValidPreUpgradeCredentialsCanRollOverToFourHundredDays(int reopenDay) throws Exception {
        // 준비. 가입하고 유지를 켜서 로그인해 쿠키를 받은 뒤, 세션을 없애요.
        String email = signUp("pre-upgrade-" + reopenDay);
        MvcResult login = login(email, true);
        Cookie original = issued(login);
        session(login).invalidate();
        // 로그인 응답에서 회원 번호를 꺼내 두어요. DB 의 줄을 고를 때 써요.
        Number id = JsonPath.read(login.getResponse().getContentAsString(), "$.id");
        // 옛 버전이 기록했을 90일 기한을 DB 에서 다시 만들어요. 배포한 날짜만으로 서버에 남은 옛 줄이
        // 살아나면 안 돼요. update 가 정확히 한 줄만 고쳤는지도 확인해요.
        Timestamp oldDeadline = Timestamp.from(time.now.plus(Duration.ofDays(90)));
        assertThat(jdbc.update("update persistent_logins set expires_at = ? where user_id = ?", oldDeadline, id))
                .isEqualTo(1);
        // 가짜 시계를 reopenDay 일 앞으로 보내요.
        time.advance(Duration.ofDays(reopenDay));
        // 91일이면 기한이 지났어요. 브라우저가 이미 만료된 쿠키를 보내더라도 서버가 직접 거부해요.
        // return 으로 이 테스트를 여기서 끝내요.
        if (reopenDay > 90) {
            denied(original);
            return;
        }
        // 89일이면 아직 기한 안이라 로그인이 이어지고, 400일짜리 새 쿠키가 나와요.
        MvcResult restored = mvc.perform(get(ME).cookie(original)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email)).andReturn();
        Cookie renewed = issued(restored);
        // 이틀 더 지나도 새 쿠키로는 계속 로그인돼요. 옛 90일 기한에 묶여 있지 않다는 뜻이에요.
        time.advance(Duration.ofDays(2));
        mvc.perform(get(ME).cookie(renewed)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 사이트를 쓰면 유지 기간이 처음 기한을 넘어서까지 늘어난다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 기한이 하루 남았을 때 사이트를 쓰면 기한이 400일 뒤로 다시 늘어나요.
    //   처음 기한(400일)이 지난 뒤에도 새 쿠키로 로그인돼요.
    // [왜 이 테스트가 있나요] 늘어나지 않으면 꾸준히 쓰는 사람도 400일 뒤에 갑자기 로그아웃돼요.
    // [따라가 보기] 1) 로그인해서 쿠키를 받아요. 2) 399일을 건너뛰고 내 정보를 물어요.
    //   3) 새 쿠키가 오고, 이틀 뒤(처음 기한을 넘긴 시점)에도 새 쿠키는 통해요.
    @Test
    void foregroundUseExtendsThePersistentLoginPastItsOriginalDeadline() throws Exception {
        String email = signUp("renew");
        Cookie original = issued(login(email, true));
        // minusDays(1)은 "하루 뺀다"는 뜻이라 400일에서 하루 모자란 399일을 건너뛰어요.
        time.advance(COOKIE_LIFETIME.minusDays(1));
        MvcResult result = mvc.perform(get(ME).cookie(original)).andExpect(status().isOk()).andReturn();
        Cookie renewed = issued(result);
        time.advance(Duration.ofDays(2));
        mvc.perform(get(ME).cookie(renewed)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 유지를 끄거나 옛 방식으로 로그인하면 세션만 쓴다
    // ------------------------------------------------------------------------------
    // [지키는 약속] rememberMe 를 false 로 보내거나 아예 안 보내면 유지 쿠키가 생기지 않아요.
    //   이때는 세션만 쓰므로 30분 쉬면 로그인이 풀려요.
    // [왜 이 테스트가 있나요] 공용 컴퓨터에서 체크를 끄고 로그인했는데 몰래 유지 쿠키가
    //   남으면 다음 사람이 그 계정에 들어올 수 있어요.
    // [따라가 보기] 1) 값 없음 또는 false 로 로그인해요. 2) 세션이 있는 동안은 200 이에요.
    //   3) 31분 뒤에는 같은 세션도 401, 세션 없이도 401 이에요.
    // (문법) boolean legacy 가 true 면 "옛 화면처럼 값을 안 보냄", false 면 "유지를 끔"을 뜻해요.
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void optOutAndLegacyLoginAreSessionOnly(boolean legacy) throws Exception {
        // 조건 ? A : B 는 "조건이 맞으면 A, 아니면 B"예요. legacy 에 따라 이메일 이름과
        // rememberMe 값(안 보냄 null, 또는 false)을 골라요.
        String email = signUp(legacy ? "legacy" : "optout");
        MvcResult login = login(email, legacy ? null : Boolean.FALSE);
        // 유지 쿠키가 아예 없으면 가장 좋아요. 있더라도 수명이 0 인 "삭제하라"는 쿠키여야 해요.
        // 기존 쿠키를 지우라는 응답은 허용해요.
        Cookie cookie = login.getResponse().getCookie(REMEMBER);
        if (cookie != null) {
            assertThat(cookie.getMaxAge()).isZero();
        }
        // 세션이 살아 있는 동안은 내 정보가 잘 나와요.
        MockHttpSession session = session(login);
        mvc.perform(get(ME).session(session)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
        // 31분이 지나면 세션도 풀리고, 쿠키 없이 새로 물어도 401 이에요.
        time.advance(Duration.ofMinutes(31));
        mvc.perform(get(ME).session(session)).andExpect(status().isUnauthorized());
        mvc.perform(get(ME)).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 유지를 끄고 다시 로그인하면 이전 유지 쿠키가 지워지고 무효가 된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 유지 쿠키를 든 채 "유지 끔"으로 로그인하면, 서버가 그 쿠키를 지우라고
    //   알리고(수명 0) 서버 쪽 기록에서도 없애요. 새 로그인의 세션은 정상으로 쓸 수 있어요.
    // [왜 이 테스트가 있나요] 브라우저가 쿠키를 안 지워도, 서버가 거부해야 안전해요.
    // [따라가 보기] 1) 유지 켜고 로그인해 쿠키를 받아요. 2) 그 쿠키를 든 채 유지 끄고 다시 로그인해요.
    //   3) 응답에 수명 0 쿠키가 오고, 옛 쿠키는 401, 새 세션은 200 이에요.
    @Test
    void turningOffRememberMeClearsAndRevokesTheEarlierCookie() throws Exception {
        String email = signUp("disable");
        Cookie original = issued(login(email, true));
        MvcResult sessionOnly = login(email, false, original);
        // satisfies(...)는 "꺼낸 값이 이 조건을 만족해야 한다"는 확인이에요. 람다 c -> ... 의 c 가 쿠키예요.
        assertThat(sessionOnly.getResponse().getCookie(REMEMBER)).isNotNull()
                .satisfies(c -> assertThat(c.getMaxAge()).isZero());
        denied(original);
        mvc.perform(get(ME).session(session(sessionOnly))).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 원래 세션이 없어져도 로그아웃하면 유지 쿠키가 무효가 된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 로그아웃하면 수명 0 쿠키가 오고, 서버 쪽 기록에서도 그 쿠키가 지워져요.
    //   세션이 남아 있든(true) 이미 없어졌든(false) 똑같아요.
    // [왜 이 테스트가 있나요] 브라우저가 쿠키를 지웠는지에만 기대면, 쿠키를 복사해 둔 사람이
    //   로그아웃 뒤에도 들어올 수 있어요.
    // [따라가 보기] 1) 로그인해서 쿠키와 세션을 받아요. 2) 로그아웃 요청에 쿠키를 싣고(세션은
    //   경우에 따라) 보내요. 3) 204(잘 됐고 돌려줄 내용은 없어요)가 오고 옛 쿠키는 401 이에요.
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void logoutRevokesEvenWhenTheOriginalSessionIsGone(boolean withSession) throws Exception {
        // 준비. 가입하고 유지를 켜서 로그인해 쿠키와 세션, 회원 번호를 받아 둬요.
        String email = signUp(withSession ? "logout-session" : "logout-cookie");
        MvcResult login = login(email, true);
        Cookie original = issued(login);
        MockHttpSession session = session(login);
        Number id = JsonPath.read(login.getResponse().getContentAsString(), "$.id");
        // 로그아웃 요청(POST /api/auth/logout)을 만들어요. X-Planner-User 는 "나는 몇 번 회원의 화면이다"라고
        // 적어 보내는 머리글이에요. AccountMatchInterceptor(문지기 3)가 지금 로그인한 회원과 같은지 봐요.
        MockHttpServletRequestBuilder request = post("/api/auth/logout").cookie(original).header(HEADER, "fetch")
                .header("X-Planner-User", id.toString());
        // withSession 이 true 면 세션도 같이 보내고, false 면 세션을 미리 없애서 쿠키만 남겨요.
        if (withSession) {
            request.session(session);
        } else {
            session.invalidate();
        }

        // 로그아웃을 보내고 204 를 확인한 뒤, 세션이 무효가 됐고 수명 0 쿠키가 왔는지 봐요.
        MvcResult logout = mvc.perform(request).andExpect(status().isNoContent()).andReturn();
        assertThat(session.isInvalid()).isTrue();
        assertThat(logout.getResponse().getCookie(REMEMBER)).isNotNull()
                .satisfies(c -> assertThat(c.getMaxAge()).isZero());
        // 브라우저가 쿠키를 지웠는지와 상관없이, 옛 쿠키를 서버가 거부해야 해요.
        denied(original);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 쿠키만 있는 로그아웃도 쓰기 표시와 계정 번호를 확인한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 세션 없이 쿠키만 든 로그아웃 요청이라도, "화면에서 온 요청" 표시가 없으면
    //   403 이고, 회원 번호가 맞지 않으면 409 ACCOUNT_CHANGED 예요. 둘 다 로그아웃되지 않아요.
    // [왜 이 테스트가 있나요] 다른 사이트가 몰래 로그아웃 요청을 보내거나, 다른 계정 화면에서 온
    //   로그아웃이 지금 계정을 끊는 일을 막기 위해서예요.
    // [따라가 보기] 1) 로그인하고 세션을 없애요. 2) 표시 없이 로그아웃하면 403 이에요.
    //   3) 회원 번호 -1 을 적어 로그아웃하면 409 예요. 4) 쿠키는 여전히 유효해요.
    @Test
    void logoutWithOnlyTheCookieStillChecksTheWriteHeaderAndAccount() throws Exception {
        // 준비. 가입하고 로그인해 쿠키를 받은 뒤, 세션을 없애서 쿠키만 남겨요.
        String email = signUp("logout-guards");
        MvcResult login = login(email, true);
        Cookie cookie = issued(login);
        session(login).invalidate();
        // HEADER("화면에서 온 요청" 표시)를 빼고 보내요. 403(허용되지 않는 요청이에요)이 와야 해요.
        mvc.perform(post("/api/auth/logout").cookie(cookie)).andExpect(status().isForbidden());
        // 표시는 있지만 회원 번호가 -1(존재할 수 없는 번호)이에요. 409 와 코드 ACCOUNT_CHANGED 가 와야 해요.
        mvc.perform(post("/api/auth/logout").cookie(cookie).header(HEADER, "fetch").header("X-Planner-User", "-1"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        // 두 번 다 거절됐으니 쿠키는 그대로 살아 있어서 내 정보가 나와요.
        mvc.perform(get(ME).cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 세션과 쿠키가 서로 다른 계정이면 어느 쪽도 로그아웃시키지 못한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 첫 번째 계정의 세션에 두 번째 계정의 쿠키를 섞어 로그아웃을 보내면 409
    //   ACCOUNT_CHANGED 로 거절되고, 쿠키를 지우라는 응답도 오지 않아요. 두 계정의 쿠키는 모두 살아 있어요.
    // [왜 이 테스트가 있나요] 같은 브라우저에서 계정을 바꿔 쓰다가 쪽지가 뒤섞여도, 엉뚱한 계정의
    //   로그인을 끊거나 지워 버리면 안 돼요.
    // [따라가 보기] 1) 계정 두 개를 만들고 각각 로그인해 쿠키를 받아요.
    //   2) 첫 계정 세션 + 둘째 계정 쿠키로 로그아웃해요. 3) 409 가 오고, 두 쿠키 모두 계속 통해요.
    @Test
    void mismatchedSessionAndCookieCannotLogOutEitherAccount() throws Exception {
        // 준비. 첫 번째 계정을 가입시키고 로그인해서 세션과 쿠키를 받아 둬요.
        String firstEmail = signUp("mismatch-first");
        MvcResult first = login(firstEmail, true);
        Cookie firstCookie = issued(first);
        // 두 번째 계정도 같은 방식으로 만들어 쿠키만 받아 둬요.
        String secondEmail = signUp("mismatch-second");
        Cookie secondCookie = issued(login(secondEmail, true));

        // 일부러 엇갈리게 보내요. 세션은 첫 번째 계정 것, 쿠키는 두 번째 계정 것이에요.
        MvcResult mismatch = mvc.perform(post("/api/auth/logout").header(HEADER, "fetch")
                        .session(session(first)).cookie(secondCookie))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"))
                .andReturn();
        // 쿠키를 지우라는 응답이 없어야 하고(null), 두 계정의 쿠키는 각자 계속 쓸 수 있어야 해요.
        assertThat(mismatch.getResponse().getCookie(REMEMBER)).isNull();
        mvc.perform(get(ME).cookie(firstCookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(firstEmail));
        mvc.perform(get(ME).cookie(secondCookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(secondEmail));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 비밀번호를 바꾸면 두 기기의 예전 쿠키가 모두 무효가 된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 한 기기에서 비밀번호를 바꾸면, 이미 발급된 유지 쿠키는 그 기기 것도 다른 기기
    //   것도 더는 통하지 않아요. 유지 쿠키에 이어진 세션도 다시 로그인해야 해요.
    // [왜 이 테스트가 있나요] 비밀번호를 바꾸는 이유는 대개 "누가 내 계정에 들어올까 봐"예요.
    //   옛 쿠키가 남아 있으면 바꾼 보람이 없어요. (서버는 비밀번호를 바꿀 때 회원의 로그인 판 번호를
    //   1 올리고, 판 번호가 다른 쿠키는 무효로 봐요.)
    // [따라가 보기] 1) 같은 계정으로 두 번 로그인해 기기 둘의 쿠키를 만들어요.
    //   2) 집 기기에서 비밀번호를 바꿔요(204). 3) 두 쿠키 모두 401 이고, 세션들도 401 이에요.
    @Test
    void changingPasswordRevokesPreviouslyIssuedCookiesOnBothDevices() throws Exception {
        String email = signUp("password");
        // "집 기기"와 "다른 기기" 두 곳에서 같은 계정으로 로그인해서 쿠키를 각각 받아요.
        MvcResult home = login(email, true);
        Cookie homeCookie = issued(home);
        MvcResult other = login(email, true);
        Cookie otherDevice = issued(other);
        MockHttpSession homeSession = session(home);
        // 비밀번호 바꾸기 요청(PUT /api/settings/password)이에요. 현재 비밀번호와 새 비밀번호를 JSON 에 담아요.
        // 잘 되면 204(잘 됐고 돌려줄 내용은 없어요)가 와요.
        mvc.perform(put("/api/settings/password").session(homeSession).cookie(homeCookie).headers(settingsHeaders(mvc, homeSession)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"plan-test-88\"}"))
                .andExpect(status().isNoContent());
        // 두 기기의 옛 쿠키는 모두 거부돼야 해요. 다른 기기의 세션도 쿠키와 함께면 401 이에요.
        denied(homeCookie);
        denied(otherDevice);
        mvc.perform(get(ME).session(session(other)).cookie(otherDevice)).andExpect(status().isUnauthorized());
        // 유지 쿠키에 연결된 세션은 어느 기기든 다시 인증해야 해요.
        // 세션만 쓰는 기기(유지를 끈 기기)의 별도 약속은 SessionEndTests 에서 확인해요.
        mvc.perform(get(ME).session(homeSession)).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 틀린 쿠키와 기한이 지난 쿠키로는 로그인되지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 진짜 쿠키의 첫 글자만 바꾼 가짜 쿠키는 거부돼요. 진짜 쿠키라도 400일하고
    //   1초가 지나면 거부돼요. 두 경우 모두 세션이 새로 열리지 않아요.
    // [왜 이 테스트가 있나요] 쿠키 값을 짐작해서 맞히거나, 기한이 끝난 쿠키를 계속 쓰는 것을 막는
    //   마지막 방어선이에요.
    // [따라가 보기] 1) 로그인해서 진짜 쿠키를 받아요. 2) 첫 글자만 바꾼 쿠키로 물으면 401 이에요.
    //   3) 400일 + 1초를 건너뛰고 진짜 쿠키로 물어도 401 이에요.
    @Test
    void wrongAndExpiredCredentialsNeverStartASession() throws Exception {
        Cookie original = issued(login(signUp("expiry"), true));
        String value = original.getValue();
        // 첫 글자가 a 면 b 로, 아니면 a 로 바꾸고 나머지는 그대로 이어 붙여서 "틀린 쿠키 값"을 만들어요.
        // charAt(0)은 첫 글자, substring(1)은 둘째 글자부터 끝까지예요.
        String wrong = (value.charAt(0) == 'a' ? "b" : "a") + value.substring(1);
        denied(new Cookie(REMEMBER, wrong));
        time.advance(COOKIE_LIFETIME.plusSeconds(1));
        denied(original);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 배경 요청은 기한을 늘리지도, 쉬는 세션을 되살리지도 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 사람이 하지 않은 "배경 요청"(알림 목록을 몇 분마다 몰래 새로 읽는 것 등)은
    //   유지 쿠키로 읽을 수는 있어도 새 세션을 만들지 않고, 쿠키도 새로 내려주지 않으며, 서버 쪽 기한도
    //   늘리지 않아요.
    // [왜 이 테스트가 있나요] 화면을 열어 둔 채 방치해도 배경 요청 때문에 로그인이 영원히 늘어나면
    //   로그인 유지의 기한 약속이 의미가 없어져요. 화면은 이 요청에 X-Planner-Background 머리글을
    //   붙여요(frontend/src/api.ts, NotificationBell.tsx).
    // [따라가 보기] 1) 로그인해서 쿠키를 받아요. 2) 399일을 건너뛰고 배경 머리글을 붙여
    //   알림 목록을 읽어요(200). 3) 세션도 새 쿠키도 없어요. 4) 이틀 뒤 그 쿠키는 거부돼요.
    @Test
    void backgroundReadsDoNotRenewOrRecreateAnIdleSession() throws Exception {
        Cookie cookie = issued(login(signUp("background"), true));
        time.advance(COOKIE_LIFETIME.minusDays(1));
        // GET /api/notifications 에 배경 머리글을 붙여 보내요. 읽기는 되지만 흔적을 남기지 않아야 해요.
        MvcResult background = mvc.perform(get("/api/notifications").cookie(cookie)
                        .header(LoginCheckInterceptor.BACKGROUND_HEADER, "1"))
                .andExpect(status().isOk()).andReturn();
        // 새 세션이 없고(null), 응답에 새 쿠키도 없어야 해요.
        assertThat(background.getRequest().getSession(false)).isNull();
        assertThat(background.getResponse().getCookie(REMEMBER)).isNull();
        // 이틀 뒤면 원래 기한(400일)이 지나요. 응답 쿠키뿐 아니라 서버 쪽 만료 시각도 늘지
        // 않았다는 증거로, 그 쿠키는 거부돼요.
        time.advance(Duration.ofDays(2));
        denied(cookie);
    }
}
