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
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;

// 진짜 웹 서버(톰캣)와 진짜 쿠키로, 로그인 유지 시간을 3초로 줄여서 확인한다 (운영은 30분).
// 브라우저 A 는 종 버튼의 조회(사람이 누르지 않은 요청)만 1초마다 보내고, 브라우저 B 는 사람이 누른 요청을 1초마다 보낸다.
// 예전에는 A 도 조회 때마다 로그인이 늘어나서 영영 풀리지 않았다 (독립 리뷰 A4·C2)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "server.servlet.session.timeout=3s")
@AutoConfigureTestDatabase
class SessionIdleServerTests {

    @LocalServerPort
    private int port;

    // 쿠키를 기억하는 브라우저 하나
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
        send(browser, "POST", "/api/auth/signup",
                "{\"email\":\"" + email + "\",\"password\":\"plan-test-77\",\"nickname\":\"확인\"}", false);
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
        // 조회만 한 브라우저: 처음에는 되다가 3초가 지나면 끝나고, 그 뒤로는 계속 401
        assertThat(leftStatuses.get(0)).isEqualTo(200);
        assertThat(leftStatuses.get(5)).isEqualTo(401);
        int firstEnd = leftStatuses.indexOf(401);
        assertThat(firstEnd).isBetween(2, 4);
        assertThat(leftStatuses.subList(firstEnd, 6)).containsOnly(401);
        assertThat(endedBody).contains("SESSION_ENDED").contains("쓰지 않아서 로그아웃되었습니다");
        // 사람이 누른 요청을 보낸 브라우저는 6초 내내 된다
        assertThat(usingStatuses).containsOnly(200);
    }

}
