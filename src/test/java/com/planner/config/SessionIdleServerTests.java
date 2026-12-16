package com.planner.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;

import com.planner.auth.AuthService;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "server.servlet.session.timeout=3s")
@AutoConfigureTestDatabase
class SessionIdleServerTests {

    @LocalServerPort
    private int port;

    @Autowired
    private AuthService authService;

    private HttpClient browser() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    }

    private HttpResponse<String> send(HttpClient browser, String method, String path, String body, boolean background)
            throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("X-Requested-With", "fetch");
        if (background) {
            builder.header(LoginCheckInterceptor.BACKGROUND_HEADER, "1");
        }
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.method(method, HttpRequest.BodyPublishers.ofString(body)).header("Content-Type", "application/json");
        }
        return browser.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpClient loggedIn(String email) throws Exception {
        HttpClient browser = browser();
        authService.createUser(email, "plan-test-77", "확인");
        assertThat(send(browser, "POST", "/api/auth/login", "{\"email\":\"" + email + "\",\"password\":\"plan-test-77\"}",
                false).statusCode()).isEqualTo(200);
        return browser;
    }

    @Test
    void onlyBackgroundPollsEndTheSessionAfterTheIdleTime() throws Exception {
        HttpClient left = loggedIn("idle-left@example.com");
        HttpClient using = loggedIn("idle-using@example.com");

        List<Integer> leftStatuses = new ArrayList<>();
        List<Integer> usingStatuses = new ArrayList<>();
        String endedBody = null;
        for (int second = 1; second <= 6; second++) {
            Thread.sleep(1000);
            HttpResponse<String> poll = send(left, "GET", "/api/notifications", null, true);
            leftStatuses.add(poll.statusCode());
            if (poll.statusCode() == 401 && endedBody == null) {
                endedBody = poll.body();
            }
            usingStatuses.add(send(using, "GET", "/api/notifications", null, false).statusCode());
        }

        System.out.println("background-only browser: " + leftStatuses + ", person using it: " + usingStatuses);
        assertThat(leftStatuses.get(0)).isEqualTo(200);
        assertThat(leftStatuses.get(5)).isEqualTo(401);
        int firstEnd = leftStatuses.indexOf(401);
        assertThat(firstEnd).isBetween(2, 4);
        assertThat(leftStatuses.subList(firstEnd, 6)).containsOnly(401);
        assertThat(endedBody).contains("SESSION_ENDED").contains("쓰지 않아서 로그아웃되었습니다");
        assertThat(usingStatuses).containsOnly(200);
    }

}
