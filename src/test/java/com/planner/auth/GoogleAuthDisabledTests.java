// ====================================================================================
// 이 파일 한눈에 보기: GoogleAuthDisabledTests.java
// ====================================================================================
// [한마디로]
// Google 로그인이 꺼져 있는 서버(우리 사이트의 Google 클라이언트 ID 가 설정되지 않은 상태)가
// 약속대로 움직이는지 확인하는 테스트예요. 식당으로 치면, "오늘은 이 메뉴를 팔지 않아요"라고
// 써 붙인 날에 손님이 그 메뉴를 시켜도 주방이 일을 시작하지 않고 정중히 거절하는지 점검하는 거예요.
//
// [왜 필요한가요]
// 설정이 없는 서버(예: 처음 설치한 개발 컴퓨터)에서도 사이트는 멀쩡히 떠야 해요. 또 꺼져 있을 때
// Google 쪽 요청이 들어와도 번호표(세션)나 "이 기기에서 로그인 유지" 쪽지(쿠키)를 건네거나
// 신분증 검사를 시작하면 안 돼요. 이런 일이 새어 나가지 않는지 확인해요.
//
// [사이트에서 언제 실행되나요]
// 사이트에서는 실행되지 않고 테스트에서만 돌아요. 이 테스트가 흉내 내는 주소는 화면의 로그인
// 화면(GoogleAuth 화면 부품)이 부르는 주소들이에요. 먼저 설정을 물어보고(config), 켜져 있으면
// 일회용 값을 받고(nonce), 신분증을 보내 로그인해요(login).
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 설정을 묻는 주소(/api/auth/google/config)는 로그인 없이 열려 있고, "꺼짐"과 빈 ID 를 알려 줘요.
// - nonce, login, signup, confirm은 503(지금은 서비스를 못 해요)으로 거절해요.
// - 번호표(세션)가 새로 만들어지지 않고, 로그인 유지 쪽지도 주지 않아요.
// - 신분증 검사기(GoogleCredentialVerifier)는 한 번도 불리지 않아요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → GoogleAuthController(Google 창구, auth 폴더) → GoogleLoginConfig(켜짐 여부를 아는 곳)
// 신분증 검사기 GoogleCredentialVerifier 는 가짜로 바꿔 끼워서 불리지 않았는지만 봐요.
//
// [이 파일에 나오는 낯선 말]
// - 503: 서버가 지금은 이 일을 할 수 없다는 뜻의 상태 코드예요.
// - 클라이언트 ID: 우리 사이트가 Google 에 등록해서 받은 공개 이름표예요. 없으면 Google 로그인은 꺼져요.
// - 번호표(세션): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. PLANNER_REMEMBER 쿠키가 "이 기기에서 로그인 유지"
//   쪽지예요.
// - 가짜(Mock): 진짜와 겉모양은 같지만, 불린 기록만 남기고 아무 일도 하지 않는 대역이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입과 로그인에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - HEADER: 바꾸는 요청에 붙이는 표시(X-Requested-With)의 이름. 테스트 도우미 TestAccounts 에 있어요.
// - verifyNoInteractions: "이 가짜가 한 번도 불리지 않았다"고 확인하는 도구
// - get, post, jsonPath, status: 가짜 요청을 만들고, 돌아온 답의 상태 코드와 JSON 칸을 확인하는 도구
// - TestConfiguration, Bean, Primary: 테스트 안에서만 쓰는 부품을 하나 더 만들고 우선하게 하는 이름표
// - MockitoBean: 진짜 부품을 가짜로 바꿔 끼우는 이름표
import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.planner.support.TestAccounts;

// @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요. 진짜 서버와 같은 부품이 다 떠요.
// @AutoConfigureMockMvc: 가짜 요청을 보내 보는 도구(MockMvc)를 준비해 달라는 이름표예요.
// @AutoConfigureTestDatabase: 진짜 DB 대신 테스트가 끝나면 사라지는 임시 DB(H2)를 쓰라는 이름표예요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class GoogleAuthDisabledTests {
    // 이 테스트에서만 쓰는 설정 상자예요. 안에 든 @Bean 이 스프링이 만들어 보관하는 부품이 돼요.
    // (@TestConfiguration: "테스트 전용 설정"이라는 이름표. proxyBeanMethods = false 는 설정을
    // 가볍게 처리하라는 옵션이라 지금은 "그런 것이 있다"로만 알아 두면 돼요.)
    @TestConfiguration(proxyBeanMethods = false)
    static class NoClient {
        // 클라이언트 ID 를 빈 글자("")로 가진 GoogleLoginConfig 를 만들어 끼워 넣어요. 빈 ID 는 "꺼짐"이에요.
        // 진짜 GoogleLoginConfig 는 컴퓨터의 환경 변수 GOOGLE_CLIENT_ID 를 읽어서, 그것이 설정된
        // 컴퓨터에서는 테스트 결과가 달라져요. 그래서 이렇게 늘 꺼진 상태로 고정해요.
        // @Primary: 같은 종류의 부품이 둘일 때 이쪽을 먼저 쓰라는 이름표예요.
        @Bean @Primary GoogleLoginConfig fixtureConfig() { return new GoogleLoginConfig(""); }
    }

    // 가짜 요청을 보내는 도구예요. 스프링이 만들어 둔 것을 넣어 줘요(@Autowired).
    @Autowired private MockMvc mvc;
    // 신분증 검사기를 가짜로 바꿔 끼워요. 가짜는 불린 기록만 남겨서, 아래에서 한 번도 불리지 않았는지 봐요.
    @MockitoBean private GoogleCredentialVerifier verifier;

    // ------------------------------------------------------------------------------
    // 테스트: Google 로그인이 꺼져 있으면 설정은 공개, 인증은 시작되지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 클라이언트 ID 가 없으면 설정 조회는 로그인 없이 200 으로 "꺼짐"을 알려 주고,
    //   일회용 값 받기, 로그인, 가입, 연결 확인은 503 으로 거절해요. 번호표나 로그인 유지 쪽지를 만들지
    //   않고, 신분증 검사기를 부르지 않아요.
    // [왜 이 테스트가 있나요] 꺼진 상태에서 요청이 일을 시작해 버리면, 설정이 안 된 서버에서
    //   엉뚱한 번호표가 쌓이거나 검사기가 이상한 입력을 받는 일이 생겨요.
    // [따라가 보기]
    //   1) 설정 주소에 GET 을 보내 200, enabled=false, clientId="" 인지 보고, 번호표가 없는지 봐요.
    //   2) nonce 주소에 POST 를 보내 503 인지, 번호표가 없는지 봐요.
    //   3) login 주소에 POST 를 보내 503 인지, 번호표와 PLANNER_REMEMBER 쿠키가 없는지 봐요.
    //   4) signup과 confirm도 503으로 거절하고 가짜 검사기가 한 번도 불리지 않았는지 봐요.
    @Test
    void disabledConfigIsPublicAndNoGoogleAuthenticationCanStart() throws Exception {
        // 1단계. 설정을 물어요. (문법) mvc.perform(...) 은 가짜 요청을 서버에 보내는 줄이에요.
        // get("/api/auth/google/config") 은 "GET 종류로 이 주소에 보낸다"는 뜻이에요. 로그인 표시는 안 붙여요.
        // .andExpect(...) 는 돌아온 답이 이래야 한다는 확인이에요. status().isOk() 는 상태 코드 200,
        // jsonPath("$.enabled").value(false) 는 JSON 답의 enabled 칸이 false 라는 확인이에요.
        // $ 는 답 전체이고, $.clientId 는 그 안의 clientId 칸이에요. .andReturn() 은 답을 변수에 받아 둬요.
        var config = mvc.perform(get("/api/auth/google/config")).andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false)).andExpect(jsonPath("$.clientId").value("")).andReturn();
        // getSession(false) 는 "번호표가 있으면 주고, 없으면 새로 만들지 말고 null 을 줘"예요.
        // null 이면 이 요청 때문에 번호표가 새로 만들어지지 않았다는 뜻이에요.
        assertThat(config.getRequest().getSession(false)).isNull();
        // 2단계. 일회용 값(nonce)을 달라고 해요. POST 는 바꾸는 요청이라서 문지기 1이 요구하는
        // 표시(HEADER, 값 "fetch")를 붙이고, 보내는 내용이 JSON 임을 알린 뒤 {"purpose":"login"} 을 실어요.
        // 꺼져 있으니 503(isServiceUnavailable)이어야 해요. 요청 안의 \" 는 글자 큰따옴표 하나예요.
        var nonce = mvc.perform(post("/api/auth/google/nonce").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content("{\"purpose\":\"login\"}")).andExpect(status().isServiceUnavailable()).andReturn();
        // 이 요청도 번호표를 만들지 않았어야 해요.
        assertThat(nonce.getRequest().getSession(false)).isNull();
        // 3단계. Google 신분증을 내밀며 로그인을 요청해요. "이 기기에서 로그인 유지"(rememberMe)도 켜 두었어요.
        // 신분증은 가짜 글자(test-only)예요. 꺼져 있으니 이번에도 503 이어야 해요.
        var login = mvc.perform(post("/api/auth/google/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content("{\"credential\":\"test-only\",\"rememberMe\":true}")).andExpect(status().isServiceUnavailable()).andReturn();
        // 번호표가 안 만들어졌는지, 그리고 로그인 유지 쪽지(PLANNER_REMEMBER 쿠키)가 응답에 없는지 봐요.
        assertThat(login.getRequest().getSession(false)).isNull();
        assertThat(login.getResponse().getCookie("PLANNER_REMEMBER")).isNull();

        var signup = mvc.perform(post("/api/auth/google/signup").header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"signupTicket":"test-only","rememberMe":true}
                                """))
                .andExpect(status().isServiceUnavailable()).andReturn();
        assertThat(signup.getRequest().getSession(false)).isNull();
        assertThat(signup.getResponse().getCookie("PLANNER_REMEMBER")).isNull();

        var confirm = mvc.perform(post("/api/auth/google/confirm").header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"linkTicket":"test-only","password":"%s","rememberMe":true}
                                """.formatted(PASSWORD)))
                .andExpect(status().isServiceUnavailable()).andReturn();
        assertThat(confirm.getRequest().getSession(false)).isNull();
        assertThat(confirm.getResponse().getCookie("PLANNER_REMEMBER")).isNull();

        var connect = mvc.perform(post("/api/auth/google/connect").header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"signupTicket":"test-only","email":"disabled@naver.com","password":"%s","rememberMe":true}
                                """.formatted(PASSWORD)))
                .andExpect(status().isServiceUnavailable()).andReturn();
        assertThat(connect.getRequest().getSession(false)).isNull();
        assertThat(connect.getResponse().getCookie("PLANNER_REMEMBER")).isNull();

        var choose = mvc.perform(post("/api/auth/google/choose").header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"choiceTicket":"test-only","account":"alternate","rememberMe":true}
                                """))
                .andExpect(status().isServiceUnavailable()).andReturn();
        assertThat(choose.getRequest().getSession(false)).isNull();
        assertThat(choose.getResponse().getCookie("PLANNER_REMEMBER")).isNull();
        verifyNoInteractions(verifier);
    }

    @Test
    void disabledGoogleCannotStartPairingOrReplaceTheLocalSession() throws Exception {
        String email = "disabled-pair@example.com";
        var local = TestAccounts.signUpAndLogin(mvc, email, "테스트");
        Object id = local.getAttribute(LoginSession.USER_ID);
        mvc.perform(post("/api/auth/google/nonce").session(local).header(HEADER, "fetch").header("X-Planner-User", id)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"purpose\":\"pair\"}"))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(post("/api/auth/google/nonce").session(local).header(HEADER, "fetch").header("X-Planner-User", id)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"purpose\":\"reauth\"}"))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(post("/api/reauth").session(local).header(HEADER, "fetch").header("X-Planner-User", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"credential\":\"test-only\",\"preparedNonce\":\"test-only\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.token").doesNotExist());
        var link = mvc.perform(post("/api/auth/google/link/confirm").session(local).header(HEADER, "fetch")
                        .headers(settingsHeaders(mvc, local)).contentType(MediaType.APPLICATION_JSON).content("""
                                {"linkTicket":"test-only","password":"%s"}
                                """.formatted(PASSWORD)))
                .andExpect(status().isServiceUnavailable()).andReturn();
        assertThat(link.getResponse().getCookie("PLANNER_REMEMBER")).isNull();
        var pair = mvc.perform(post("/api/auth/google/pair").session(local).header(HEADER, "fetch")
                        .headers(settingsHeaders(mvc, local))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"credential":"test-only","email":"%s","password":"%s","rememberMe":true}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isServiceUnavailable()).andReturn();
        assertThat(pair.getResponse().getCookie("PLANNER_REMEMBER")).isNull();
        mvc.perform(get("/api/auth/me").session(local)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        verifyNoInteractions(verifier);
    }
}
