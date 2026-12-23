package com.planner;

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
import com.planner.notification.ReminderMailer;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = { "spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop",
                "planner.mail.outbox.enabled=true" })
@ActiveProfiles("prod")
@AutoConfigureTestDatabase
class ProdProfileServerTests {

    @LocalServerPort
    private int port;

    @Autowired
    private AuthService authService;

    private final HttpClient client = HttpClient.newHttpClient();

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
        authService.createUser("prod-cookie@example.com", "plan-test-77", "운영");

        HttpResponse<String> login = send("POST", "/api/auth/login",
                "{\"email\":\"prod-cookie@example.com\",\"password\":\"plan-test-77\"}",
                "X-Requested-With", "fetch", "X-Forwarded-Proto", "https");

        assertThat(login.statusCode()).isEqualTo(200);
        List<String> cookies = login.headers().allValues("Set-Cookie");
        assertThat(cookies).hasSize(1);
        assertThat(cookies.get(0)).startsWith("JSESSIONID=").contains("Secure").contains("HttpOnly")
                .contains("SameSite=Lax");
    }

    @Test
    void wrongAddressShowsOurPageInsteadOfSpringDefault() throws Exception {
        HttpResponse<String> page = send("GET", "/login", null, "Accept", "text/html");
        assertThat(page.statusCode()).isEqualTo(404);
        assertThat(page.body()).contains("페이지를 찾을 수 없어요").doesNotContain("Whitelabel");

        HttpResponse<String> data = send("GET", "/login", null, "Accept", "application/json");
        assertThat(data.statusCode()).isEqualTo(404);
        assertThat(data.headers().firstValue("Content-Type").orElse("")).contains("json");
    }

    @Test
    void hstsOnlyWhenNginxSaysHttps() throws Exception {
        HttpResponse<String> plain = send("GET", "/api/auth/me", null);
        assertThat(plain.statusCode()).isEqualTo(401);
        assertThat(plain.headers().firstValue("Strict-Transport-Security")).isEmpty();
        assertThat(plain.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");

        HttpResponse<String> viaNginx = send("GET", "/api/auth/me", null, "X-Forwarded-Proto", "https");
        assertThat(viaNginx.headers().allValues("Strict-Transport-Security")).containsExactly("max-age=31536000");
    }

    @Test
    void loginLimitCountsTheAddressNginxForwards() throws Exception {
        for (int i = 0; i < LoginAttemptLimiter.IP_LIMIT; i++) {
            HttpResponse<String> wrong = send("POST", "/api/auth/login",
                    "{\"email\":\"prod-nobody" + i + "@example.com\",\"password\":\"plan-test-77\"}",
                    "X-Requested-With", "fetch", "X-Forwarded-For", "203.0.113.50");
            assertThat(wrong.statusCode()).isEqualTo(401);
        }

        HttpResponse<String> blocked = send("POST", "/api/auth/login",
                "{\"email\":\"prod-other@example.com\",\"password\":\"plan-test-77\"}",
                "X-Requested-With", "fetch", "X-Forwarded-For", "203.0.113.50");
        assertThat(blocked.statusCode()).isEqualTo(429);
        assertThat(blocked.body()).contains("로그인 시도가 너무 많습니다.");
        assertThat(blocked.headers().firstValue("Retry-After")).isPresent();

        HttpResponse<String> other = send("POST", "/api/auth/login",
                "{\"email\":\"prod-other@example.com\",\"password\":\"plan-test-77\"}",
                "X-Requested-With", "fetch", "X-Forwarded-For", "203.0.113.51");
        assertThat(other.statusCode()).isEqualTo(401);
    }

    @Test
    void indexHtmlIsAlwaysSentFresh() throws Exception {
        for (String path : new String[] { "/", "/index.html" }) {
            HttpResponse<String> first = send("GET", path, null);
            assertThat(first.statusCode()).isEqualTo(200);
            assertThat(first.body()).contains("테스트용 index.html");
            assertThat(first.headers().firstValue("Last-Modified")).isEmpty();
            assertThat(first.headers().firstValue("Cache-Control")).hasValue("no-cache");
            HttpResponse<String> again = send("GET", path, null, "If-Modified-Since", "Fri, 31 Dec 2100 23:59:59 GMT");
            assertThat(again.statusCode()).isEqualTo(200);
            assertThat(again.body()).contains("테스트용 index.html");
        }
        HttpResponse<String> asset = send("GET", "/assets/test-asset.js", null);
        assertThat(asset.statusCode()).isEqualTo(200);
        assertThat(asset.headers().firstValue("Cache-Control")).hasValue("max-age=31536000, public, immutable");
    }

    @Test
    void productionResponsesAreCompressed() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/assets/test-large.js"))
                .header("Accept-Encoding", "gzip").GET().build();
        HttpResponse<byte[]> asset = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        assertThat(asset.statusCode()).isEqualTo(200);
        assertThat(asset.headers().firstValue("Content-Encoding")).hasValue("gzip");
        assertThat(asset.body()).hasSizeGreaterThan(2);
        assertThat(asset.body()[0]).isEqualTo((byte) 0x1f);
        assertThat(asset.body()[1]).isEqualTo((byte) 0x8b);
    }

    @Test
    void plannerPathsServeTheSameIndexHtml() throws Exception {
        for (String path : new String[] { "/calendar", "/calendar/", "/task", "/task/" }) {
            HttpResponse<String> page = send("GET", path, null);
            assertThat(page.statusCode()).isEqualTo(200);
            assertThat(page.body()).contains("테스트용 index.html");
            assertThat(page.headers().firstValue("Cache-Control")).hasValue("no-cache");
        }
    }

    @Test
    void retiredDemoPagesAreNotServed() throws Exception {
        for (String path : List.of("/demo", "/demo/")) {
            assertThat(send("GET", path, null).statusCode()).as(path).isEqualTo(404);
        }
    }

    @Test
    void retiredDemoApisHaveNoPublicAccess() throws Exception {
        HttpResponse<String> read = send("GET", "/api/demo", null);
        assertThat(read.statusCode()).isEqualTo(401);
        assertThat(read.headers().allValues("Set-Cookie")).isEmpty();
        assertThat(send("POST", "/api/demo/schedules", "{}", "X-Requested-With", "fetch").statusCode()).isEqualTo(401);
        assertThat(send("DELETE", "/api/demo", null, "X-Requested-With", "fetch").statusCode()).isEqualTo(401);
    }

    @Test
    void apiAnswersAreNotStored() throws Exception {
        HttpResponse<String> me = send("GET", "/api/auth/me", null);
        assertThat(me.statusCode()).isEqualTo(401);
        assertThat(me.headers().firstValue("Cache-Control")).hasValue("no-store");
    }

    @Test
    void localMailOutboxStaysDisabledInProdEvenWithExplicitOverride(@Autowired ReminderMailer mailer) throws Exception {
        assertThat(mailer.outboxEnabled()).isFalse();
        assertThat(mailer.outboxMessages()).isEmpty();
        assertThat(send("GET", "/api/auth/mail-outbox", null).statusCode()).isEqualTo(404);
        HttpResponse<String> signup = send("POST", "/api/auth/signup",
                "{\"email\":\"prod-signup@example.com\",\"password\":\"plan-test-77\",\"nickname\":\"운영\"}",
                "X-Requested-With", "fetch");
        assertThat(signup.statusCode()).isEqualTo(503);
        assertThat(signup.body()).contains("메일 발송이 설정되지 않아 회원가입을 사용할 수 없습니다.");
        assertThat(authService.emailExists("prod-signup@example.com")).isFalse();
    }

    @Test
    void errorAnswersHaveNoStackTrace() throws Exception {
        HttpResponse<String> broken = send("POST", "/api/auth/login", "{", "X-Requested-With", "fetch",
                "Accept", "application/json");
        assertThat(broken.statusCode()).isEqualTo(400);
        assertThat(broken.body()).contains("\"status\":400")
                .doesNotContain("trace").doesNotContain("exception").doesNotContain("Exception")
                .doesNotContain("com.planner").doesNotContain("at org.");
        assertThat(broken.headers().firstValue("X-Frame-Options")).hasValue("DENY");
        assertThat(broken.headers().firstValue("Content-Security-Policy")).isPresent();

        HttpResponse<String> missing = send("GET", "/no-such-page", null, "Accept", "application/json");
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(missing.body()).doesNotContain("trace").doesNotContain("Exception");
        assertThat(missing.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
    }

}
