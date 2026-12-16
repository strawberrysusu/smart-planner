// ====================================================================================
// 이 파일 한눈에 보기: ProdProfileServerTests.java
// ====================================================================================
// [한마디로]
// 실제 운영 서버와 같은 설정(prod)으로 진짜 웹 서버를 띄워 놓고, 요청을 보내서 답이 안전하게
// 나오는지 확인하는 테스트예요. 식당으로 치면 개업 전에 진짜 영업 때와 똑같은 규칙으로
// 가짜 손님을 받아 보는 거예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 로그인 쿠키에 Secure, HttpOnly, SameSite 표시가 붙는다
// - https 로 들어온 요청에만 "앞으로 https 로만 열어" 머리글(HSTS)이 붙는다
// - nginx 가 알려 준 실제 접속 주소를 기준으로 로그인 시도 횟수를 센다
// - index.html 은 언제나 새로 받고, /assets/ 파일은 1년 동안 저장해 둔다
// - API 의 답은 브라우저가 저장하지 않는다
// - 오류 답에는 서버 내부 사정이 없고, 보안 머리글은 붙는다
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [이 파일에 나오는 낯선 말]
// - nginx: 실제 서버 앞에서 손님(브라우저)의 요청을 먼저 받아 우리 서버로 넘겨 주는 프로그램이에요.
// - 머리글(헤더): 응답이나 요청의 본문과 별개로 앞에 붙는 안내 줄이에요.
// - 프로필(prod 등): 상황별 설정 묶음이에요. prod 는 실제 서버에서 쓰는 설정이에요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 200 잘 됐어요 / 400 보낸 내용이 잘못됐어요 /
//   401 로그인이 필요해요 / 404 그런 것이 없어요 / 429 너무 자주 시도했어요
// - assertThat(...): "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패(빨간색)해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner 폴더(패키지)에 있어요. 우리 자바 코드의 가장 위 폴더예요.
package com.planner;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - assertThat: 값이 기대와 같은지 확인하는 줄을 쓰게 해 줘요
// - HttpClient, HttpRequest, HttpResponse: 자바에 들어 있는, 요청을 보내고 답을 받는 도구
// - Test, SpringBootTest, ActiveProfiles 등: 테스트 클래스 위에 붙이는 이름표들
// - LoginAttemptLimiter: 로그인 시도 횟수를 세는 우리 서버의 부품 (횟수 한도를 가져다 써요)
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import com.planner.auth.AuthService;
import com.planner.auth.LoginAttemptLimiter;

// 운영 설정(application-prod.properties)으로 진짜 웹 서버(톰캣)를 띄워서, nginx 뒤에 섰을 때처럼 요청을 보내 본다.
// 가짜 요청(MockMvc)으로는 볼 수 없는 것 — 쿠키의 Secure 표시, nginx 가 붙이는 X-Forwarded-* 머리글 처리, 오류 답의 모양 — 을 확인한다.
// DB 는 MySQL 대신 메모리 속 DB(H2)를 쓴다
// 쉽게 말하면 이렇게 켜 달라는 뜻이에요.
// - @SpringBootTest(RANDOM_PORT): 스프링을 통째로 켜고, 비어 있는 번호의 문(포트)으로 진짜 웹 서버도 열어요.
// - @ActiveProfiles("prod"): 실제 서버 설정 묶음(prod)을 써요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 써요.
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("prod")
@AutoConfigureTestDatabase
class ProdProfileServerTests {

    // 테스트용 웹 서버가 어느 번호의 문(포트)으로 열렸는지 스프링이 여기에 넣어 줘요. 매번 달라져요.
    @LocalServerPort
    private int port;

    @Autowired
    private AuthService authService;

    // 요청을 보내는 가짜 손님이에요. 한 번 만들어 두고 계속 써요.
    private final HttpClient client = HttpClient.newHttpClient();

    // ------------------------------------------------------------------------------
    // send: 우리 서버에 요청 하나를 보내고 답을 돌려받는 도우미
    // ------------------------------------------------------------------------------
    // [하는 일] 방금 열린 테스트 서버에 요청을 보내고 응답을 받아 와요.
    // [언제 불리나요] 아래 테스트들이 요청을 보낼 때마다 불러요.
    // [받는 것] method = 요청의 종류(GET, POST), path = 주소, body = 보낼 JSON(없으면 null),
    //   headers = 덧붙일 머리글
    // [돌려주는 것] 서버가 보낸 응답(상태 코드, 머리글, 본문)
    // headers 는 "이름", "값", "이름", "값" ... 순서
    private HttpResponse<String> send(String method, String path, String body, String... headers)
            throws IOException, InterruptedException {
        // 1단계. 요청을 만들 틀을 준비해요. 주소는 내 컴퓨터(127.0.0.1)의 테스트 서버 문이에요.
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        // 2단계. 보낼 내용(body)이 없으면 빈 요청, 있으면 JSON 이라고 알리고 글자로 실어요.
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.method(method, HttpRequest.BodyPublishers.ofString(body))
                    .header("Content-Type", "application/json");
        }
        // 3단계. 이름과 값 두 개씩 짝지어 머리글을 붙여요. (i 는 2 씩 건너뛰어요)
        for (int i = 0; i < headers.length; i += 2) {
            builder.header(headers[i], headers[i + 1]);
        }
        // 4단계. 요청을 보내고, 본문을 글자로 받은 응답을 돌려줘요.
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 로그인 쿠키는 https 로만 보내고, 자바스크립트로 못 읽게 한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 로그인하면 받는 쿠키(JSESSIONID)에 Secure, HttpOnly, SameSite=Lax 표시가 붙는다.
    //   Secure 는 https 로만 보낸다, HttpOnly 는 화면의 자바스크립트가 못 읽는다,
    //   SameSite=Lax 는 다른 사이트에서 시작된 요청에는 쿠키를 함부로 싣지 않는다는 뜻이에요.
    // [왜 이 테스트가 있나요] 이 표시가 빠지면 로그인 번호표를 훔쳐 가기 쉬워져요.
    //   설정 파일(application-prod.properties)의 한 줄이 지워져도 여기서 잡혀요.
    // [따라가 보기] 1) 회원을 하나 만들어요. 2) https 로 들어왔다는 머리글을 달고 로그인해요.
    //   3) 응답의 Set-Cookie 한 줄에 위 표시가 모두 있는지 봐요.
    @Test
    void sessionCookieIsSecureAndHttpOnly() throws Exception {
        // 준비. 운영 설정에서는 로컬 발송함이 꺼져 있어 회원가입 인증 메일을 보낼 수 없으므로,
        // 이 쿠키 테스트에 필요한 회원을 서버 안에서 바로 만들어 둬요.
        authService.createUser("prod-cookie@example.com", "plan-test-77", "운영");

        // 실행. nginx 가 붙여 주는 X-Forwarded-Proto: https 를 직접 달아서 로그인해요.
        HttpResponse<String> login = send("POST", "/api/auth/login",
                "{\"email\":\"prod-cookie@example.com\",\"password\":\"plan-test-77\"}",
                "X-Requested-With", "fetch", "X-Forwarded-Proto", "https");

        // 확인. 로그인은 200(잘 됐어요)이고, Set-Cookie 는 딱 한 줄이어야 해요.
        assertThat(login.statusCode()).isEqualTo(200);
        List<String> cookies = login.headers().allValues("Set-Cookie");
        assertThat(cookies).hasSize(1);
        // 그 한 줄이 JSESSIONID 로 시작하고 세 가지 표시를 모두 담고 있어야 해요.
        assertThat(cookies.get(0)).startsWith("JSESSIONID=").contains("Secure").contains("HttpOnly")
                .contains("SameSite=Lax");
    }

    // ------------------------------------------------------------------------------
    // 테스트: "https 로만 열어" 머리글(HSTS)은 https 로 들어온 요청에만 붙는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 그냥 요청에는 Strict-Transport-Security 가 없고, nginx 가 "https 로 왔다"고
    //   알려 준 요청에는 max-age=31536000(1년)으로 붙는다. nosniff 머리글은 어느 쪽이든 붙는다.
    // [왜 이 테스트가 있나요] 내 PC 의 http 주소에 이 머리글이 붙으면 브라우저가 https 로만
    //   열려고 해서 개발이 막혀요. 반대로 운영에서 빠지면 보호가 사라져요.
    // [따라가 보기] 1) 머리글 없이 /api/auth/me 를 불러요. 2) 로그인 전이라 401 이고 HSTS 는 없어요.
    //   3) X-Forwarded-Proto: https 를 달고 다시 부르면 HSTS 가 붙어요.
    @Test
    void hstsOnlyWhenNginxSaysHttps() throws Exception {
        // 준비 없이 바로 실행. 로그인 안 한 상태로 "내 정보"를 물어요.
        // 확인. 401(로그인이 필요해요)이고, HSTS 는 비어 있고(isEmpty), nosniff 는 있어야 해요.
        HttpResponse<String> plain = send("GET", "/api/auth/me", null);
        assertThat(plain.statusCode()).isEqualTo(401);
        assertThat(plain.headers().firstValue("Strict-Transport-Security")).isEmpty();
        // firstValue(...) 는 그 이름의 머리글이 있으면 값을, 없으면 "비어 있음"을 돌려줘요.
        // hasValue("nosniff") 는 "값이 nosniff 와 같다"는 확인이에요.
        assertThat(plain.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");

        // nginx 가 "https 로 들어왔다"고 알려 준 요청 (X-Forwarded-Proto: https)
        // 실행. 위와 같은 요청에 https 였다는 표시만 더했어요. 확인. HSTS 가 정확히 이 값 하나로 붙어요.
        HttpResponse<String> viaNginx = send("GET", "/api/auth/me", null, "X-Forwarded-Proto", "https");
        assertThat(viaNginx.headers().allValues("Strict-Transport-Security")).containsExactly("max-age=31536000");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 로그인 시도 제한은 nginx 가 알려 준 "실제 접속 주소" 기준으로 센다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 주소(203.0.113.50)에서 한도(LoginAttemptLimiter 의 IP_LIMIT, 100번)만큼
    //   틀리면 다음 시도는 429 와 Retry-After 머리글로 막힌다. 다른 주소(203.0.113.51)는 안 막힌다.
    // [왜 이 테스트가 있나요] nginx 뒤에서는 모든 요청이 같은 컴퓨터(127.0.0.1)에서 온 것처럼 보여요.
    //   진짜 주소를 못 읽으면 한 명이 틀릴 때 모든 손님이 같이 막혀요.
    // [따라가 보기] 1) 이메일을 매번 바꿔 가며 100번 틀려요(전부 401). 2) 101번째는 429 예요.
    //   3) 주소만 바꾸면 다시 401 이라서, 막힌 것은 그 주소뿐임을 알 수 있어요.
    @Test
    void loginLimitCountsTheAddressNginxForwards() throws Exception {
        // nginx 가 알려 준 실제 접속 주소 203.0.113.50 에서 이메일을 바꿔 가며 정한 횟수(100번)만큼 틀림
        // (문법) for 는 같은 일을 여러 번 되풀이해요. i 가 0 부터 한도 직전까지 하나씩 늘어나요.
        for (int i = 0; i < LoginAttemptLimiter.IP_LIMIT; i++) {
            HttpResponse<String> wrong = send("POST", "/api/auth/login",
                    "{\"email\":\"prod-nobody" + i + "@example.com\",\"password\":\"plan-test-77\"}",
                    "X-Requested-With", "fetch", "X-Forwarded-For", "203.0.113.50");
            // 없는 회원이라 로그인은 401(로그인이 필요해요)로 거절돼요. 이때 횟수가 하나씩 쌓여요.
            assertThat(wrong.statusCode()).isEqualTo(401);
        }

        // 한도를 채운 같은 주소에서 한 번 더 시도해요.

        HttpResponse<String> blocked = send("POST", "/api/auth/login",
                "{\"email\":\"prod-other@example.com\",\"password\":\"plan-test-77\"}",
                "X-Requested-With", "fetch", "X-Forwarded-For", "203.0.113.50");
        // 429(너무 자주 시도했어요), 안내 문장, 몇 초 뒤에 다시 하라는 Retry-After 머리글이 있어야 해요.
        assertThat(blocked.statusCode()).isEqualTo(429);
        assertThat(blocked.body()).contains("로그인 시도가 너무 많습니다.");
        assertThat(blocked.headers().firstValue("Retry-After")).isPresent();

        // 같은 컴퓨터(127.0.0.1)를 거쳐 왔어도 실제 주소가 다르면 막히지 않는다
        HttpResponse<String> other = send("POST", "/api/auth/login",
                "{\"email\":\"prod-other@example.com\",\"password\":\"plan-test-77\"}",
                "X-Requested-With", "fetch", "X-Forwarded-For", "203.0.113.51");
        assertThat(other.statusCode()).isEqualTo(401);
    }

    // ------------------------------------------------------------------------------
    // 테스트: index.html 은 언제나 새로 받고, /assets/ 파일은 1년 저장한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] "/" 와 "/index.html" 은 Last-Modified 없이 Cache-Control: no-cache 로 나가고,
    //   브라우저가 "더 새것을 갖고 있어요"라고 물어도 304 가 아니라 지금 파일을 200 으로 준다.
    //   /assets/ 아래 파일은 max-age=31536000, public, immutable 로 나간다.
    // [왜 이 테스트가 있나요] 이 약속이 깨지면 새 버전을 올린 뒤에도 손님 화면이 옛 index.html 을
    //   붙잡고 없어진 파일을 찾다가 하얀 화면이 될 수 있어요. (WebConfig 와 application.properties 참고)
    // [따라가 보기] 1) 두 주소를 차례로 불러요. 2) 머리글을 확인하고, 아주 먼 미래 날짜로 다시 물어요.
    //   3) 마지막에 /assets/ 파일을 불러 1년 저장 규칙을 확인해요.
    // 독립 리뷰 F4: index.html 이 jar 파일 시각(Last-Modified)으로 304 를 받을 수 있어서, 예전 jar 로 되돌리면
    // 브라우저가 새 버전의 index.html 을 계속 썼다. 이제 index.html 은 언제나 새로 받는다 (테스트용 index.html 로 확인)
    @Test
    void indexHtmlIsAlwaysSentFresh() throws Exception {
        // 두 주소를 같은 방식으로 확인해요. (문법) for (String path : 목록) 은 목록의 글자를 하나씩 꺼내요.
        for (String path : new String[] { "/", "/index.html" }) {
            HttpResponse<String> first = send("GET", path, null);
            assertThat(first.statusCode()).isEqualTo(200);
            assertThat(first.body()).contains("테스트용 index.html");
            // Last-Modified(파일 시각)가 없어야 해요. 있으면 브라우저가 시각만 보고 옛 파일을 재사용해요.
            assertThat(first.headers().firstValue("Last-Modified")).isEmpty();
            assertThat(first.headers().firstValue("Cache-Control")).hasValue("no-cache");
            // 더 새 index.html 을 가진 브라우저(예전 jar 로 되돌린 경우)가 물어도 304 가 아니라 지금 파일을 준다
            HttpResponse<String> again = send("GET", path, null, "If-Modified-Since", "Fri, 31 Dec 2100 23:59:59 GMT");
            assertThat(again.statusCode()).isEqualTo(200);
            assertThat(again.body()).contains("테스트용 index.html");
        }
        // 이름에 내용의 지문이 붙는 /assets/ 파일은 그대로 1년 동안 다시 묻지 않는다
        // (31536000 은 1년을 초로 센 값이에요. 테스트용 파일은 src/test/resources/static 에 있어요.)
        HttpResponse<String> asset = send("GET", "/assets/test-asset.js", null);
        assertThat(asset.statusCode()).isEqualTo(200);
        assertThat(asset.headers().firstValue("Cache-Control")).hasValue("max-age=31536000, public, immutable");
    }

    // ------------------------------------------------------------------------------
    // 테스트: /calendar 와 /task/ 로 새로고침해도 화면 파일이 온다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 주소창에 /calendar, /calendar/, /task, /task/ 를 직접 적어도 index.html 이 200 으로 온다.
    // [왜 이 테스트가 있나요] React 화면은 한 파일 안에서 주소를 보고 달력·할 일 화면을 고르므로,
    //   서버가 이 주소들에도 같은 index.html 을 주지 않으면 새로고침·링크 공유 때 404 가 나요.
    @Test
    void plannerPathsServeTheSameIndexHtml() throws Exception {
        for (String path : new String[] { "/calendar", "/calendar/", "/task", "/task/" }) {
            HttpResponse<String> page = send("GET", path, null);
            assertThat(page.statusCode()).isEqualTo(200);
            assertThat(page.body()).contains("테스트용 index.html");
            assertThat(page.headers().firstValue("Cache-Control")).hasValue("no-cache");
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: API 의 답은 브라우저가 저장하지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] /api/ 로 시작하는 주소의 응답에는 Cache-Control: no-store 가 붙는다.
    // [왜 이 테스트가 있나요] 내 일정 같은 개인 정보가 브라우저의 저장 공간에 남으면,
    //   같은 컴퓨터를 쓰는 다음 사람이 볼 수 있어요. (SecurityHeadersFilter 가 붙여요)
    // [따라가 보기] 1) 로그인 없이 /api/auth/me 를 불러요. 2) 401 이어도 no-store 가 붙어 있어요.
    // 독립 리뷰 A8·D14: API 의 답(개인 정보)은 브라우저가 디스크에 저장하지 않게 한다
    @Test
    void apiAnswersAreNotStored() throws Exception {
        HttpResponse<String> me = send("GET", "/api/auth/me", null);
        assertThat(me.statusCode()).isEqualTo(401);
        assertThat(me.headers().firstValue("Cache-Control")).hasValue("no-store");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 운영에서는 로컬 메일 발송함이 꺼져 있고 인증번호가 노출되지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 운영 설정(prod)에서는 GET /api/auth/mail-outbox 가 404 이고,
    //   SMTP 가 없을 때 회원가입 인증번호 요청은 503 으로 거절된다.
    // [왜 이 테스트가 있나요] application-prod.properties 의 발송함 끄기 설정이 사라지면
    //   운영 서버가 인증번호와 메일 내용을 누구나 읽는 API 로 내보내게 된다.
    @Test
    void localMailOutboxIsDisabledInProd() throws Exception {
        HttpResponse<String> outbox = send("GET", "/api/auth/mail-outbox", null);
        assertThat(outbox.statusCode()).isEqualTo(404);

        HttpResponse<String> signup = send("POST", "/api/auth/signup",
                "{\"email\":\"prod-signup@example.com\",\"password\":\"plan-test-77\",\"nickname\":\"운영\"}",
                "X-Requested-With", "fetch");
        assertThat(signup.statusCode()).isEqualTo(503);
        assertThat(signup.body()).contains("메일 발송이 설정되지 않아 회원가입을 사용할 수 없습니다.");
        assertThat(authService.emailExists("prod-signup@example.com")).isFalse();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 오류 답에는 서버 내부 사정이 없고, 보안 머리글은 붙는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 깨진 JSON(400)과 없는 주소(404)의 답에 오류가 난 코드 위치, 예외 이름 같은
    //   내부 사정이 들어 있지 않다. 오류 답에도 X-Frame-Options 등 보안 머리글이 붙는다.
    // [왜 이 테스트가 있나요] 내부 사정이 밖에 보이면 공격하는 사람에게 단서가 돼요.
    //   (application-prod.properties 의 spring.web.error.* 설정이 이것을 막아요)
    // [따라가 보기] 1) 일부러 "{" 만 보내 400 을 받아요. 2) 본문에 trace, Exception 등이 없는지 봐요.
    //   3) 없는 주소로 404 를 받아 같은 방식으로 확인해요.
    @Test
    void errorAnswersHaveNoStackTrace() throws Exception {
        // 깨진 JSON → 스프링이 만든 400 오류 답
        HttpResponse<String> broken = send("POST", "/api/auth/login", "{", "X-Requested-With", "fetch",
                "Accept", "application/json");
        assertThat(broken.statusCode()).isEqualTo(400);
        // contains 는 "들어 있다", doesNotContain 은 "들어 있지 않다"는 확인이에요.
        assertThat(broken.body()).contains("\"status\":400")
                .doesNotContain("trace").doesNotContain("exception").doesNotContain("Exception")
                .doesNotContain("com.planner").doesNotContain("at org.");
        // 오류 답에도 보안 머리글이 붙는다
        assertThat(broken.headers().firstValue("X-Frame-Options")).hasValue("DENY");
        assertThat(broken.headers().firstValue("Content-Security-Policy")).isPresent();

        // 없는 화면 주소 → 404, 역시 내부 사정이 없다
        HttpResponse<String> missing = send("GET", "/no-such-page", null, "Accept", "application/json");
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(missing.body()).doesNotContain("trace").doesNotContain("Exception");
        assertThat(missing.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
    }

}
