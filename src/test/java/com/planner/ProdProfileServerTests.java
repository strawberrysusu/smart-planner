package com.planner;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import com.planner.auth.LoginAttemptLimiter;

// 운영 설정(application-prod.properties)으로 진짜 웹 서버(톰캣)를 띄워서, nginx 뒤에 섰을 때처럼 요청을 보내 본다.
// 가짜 요청(MockMvc)으로는 볼 수 없는 것 — 쿠키의 Secure 표시, nginx 가 붙이는 X-Forwarded-* 머리글 처리, 오류 답의 모양 — 을 확인한다.
// DB 는 MySQL 대신 메모리 속 DB(H2)를 쓴다
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("prod")
@AutoConfigureTestDatabase
class ProdProfileServerTests {

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newHttpClient();

    // headers 는 "이름", "값", "이름", "값" ... 순서
    private HttpResponse<String> send(String method, String path, String body, String... headers)
            throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.method(method, HttpRequest.BodyPublishers.ofString(body))
                    .header("Content-Type", "application/json");
        }
        for (int i = 0; i < headers.length; i += 2) {
            builder.header(headers[i], headers[i + 1]);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void sessionCookieIsSecureAndHttpOnly() throws Exception {
        send("POST", "/api/auth/signup",
                "{\"email\":\"prod-cookie@example.com\",\"password\":\"password1\",\"nickname\":\"운영\"}",
                "X-Requested-With", "fetch");

        HttpResponse<String> login = send("POST", "/api/auth/login",
                "{\"email\":\"prod-cookie@example.com\",\"password\":\"password1\"}",
                "X-Requested-With", "fetch", "X-Forwarded-Proto", "https");

        assertThat(login.statusCode()).isEqualTo(200);
        List<String> cookies = login.headers().allValues("Set-Cookie");
        assertThat(cookies).hasSize(1);
        assertThat(cookies.get(0)).startsWith("JSESSIONID=").contains("Secure").contains("HttpOnly")
                .contains("SameSite=Lax");
    }

    @Test
    void hstsOnlyWhenNginxSaysHttps() throws Exception {
        HttpResponse<String> plain = send("GET", "/api/auth/me", null);
        assertThat(plain.statusCode()).isEqualTo(401);
        assertThat(plain.headers().firstValue("Strict-Transport-Security")).isEmpty();
        assertThat(plain.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");

        // nginx 가 "https 로 들어왔다"고 알려 준 요청 (X-Forwarded-Proto: https)
        HttpResponse<String> viaNginx = send("GET", "/api/auth/me", null, "X-Forwarded-Proto", "https");
        assertThat(viaNginx.headers().allValues("Strict-Transport-Security")).containsExactly("max-age=31536000");
    }

    @Test
    void loginLimitCountsTheAddressNginxForwards() throws Exception {
        // nginx 가 알려 준 실제 접속 주소 203.0.113.50 에서 이메일을 바꿔 가며 정한 횟수(100번)만큼 틀림
        for (int i = 0; i < LoginAttemptLimiter.IP_LIMIT; i++) {
            HttpResponse<String> wrong = send("POST", "/api/auth/login",
                    "{\"email\":\"prod-nobody" + i + "@example.com\",\"password\":\"password1\"}",
                    "X-Requested-With", "fetch", "X-Forwarded-For", "203.0.113.50");
            assertThat(wrong.statusCode()).isEqualTo(401);
        }

        HttpResponse<String> blocked = send("POST", "/api/auth/login",
                "{\"email\":\"prod-other@example.com\",\"password\":\"password1\"}",
                "X-Requested-With", "fetch", "X-Forwarded-For", "203.0.113.50");
        assertThat(blocked.statusCode()).isEqualTo(429);
        assertThat(blocked.body()).contains("로그인 시도가 너무 많습니다.");
        assertThat(blocked.headers().firstValue("Retry-After")).isPresent();

        // 같은 컴퓨터(127.0.0.1)를 거쳐 왔어도 실제 주소가 다르면 막히지 않는다
        HttpResponse<String> other = send("POST", "/api/auth/login",
                "{\"email\":\"prod-other@example.com\",\"password\":\"password1\"}",
                "X-Requested-With", "fetch", "X-Forwarded-For", "203.0.113.51");
        assertThat(other.statusCode()).isEqualTo(401);
    }

    @Test
    void errorAnswersHaveNoStackTrace() throws Exception {
        // 깨진 JSON → 스프링이 만든 400 오류 답
        HttpResponse<String> broken = send("POST", "/api/auth/login", "{", "X-Requested-With", "fetch",
                "Accept", "application/json");
        assertThat(broken.statusCode()).isEqualTo(400);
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
