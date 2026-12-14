// 이 파일 한눈에 보기: GeoIpServiceTests.java
// 바깥 인터넷 대신 이 컴퓨터 안의 작은 HTTP 서버를 띄워서 IP 국가 조회를 확인해요.
// 성공·실패·사설 IP·캐시·기능 끄기를 각각 확인해요.
package com.planner.holiday;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.json.JsonMapper;

class GeoIpServiceTests {

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    // 203.0.113.7 은 성공, 203.0.113.8 은 실패로 답하는 가짜 위치 서비스예요.
    // 203.0.113.0/24 는 문서용으로 비워 둔 공인 IP 대역이라 사설 IP 검사에 걸리지 않아요.
    private String startServer(AtomicInteger calls) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            String path = exchange.getRequestURI().getPath();
            String body = path.equals("/203.0.113.7")
                    ? "{\"success\":true,\"country_code\":\"JP\"}"
                    : "{\"success\":false,\"country_code\":\"\"}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/";
    }

    private GeoIpService service(String endpoint, boolean enabled) {
        return new GeoIpService(enabled, endpoint, "KR", Duration.ofSeconds(2), JsonMapper.builder().build());
    }

    @Test
    void 외부_서비스가_알려준_나라_코드를_읽고_같은_IP는_다시_묻지_않는다() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        GeoIpService geo = service(startServer(calls), true);

        GeoIpService.GeoLocation first = geo.locate("203.0.113.7");
        GeoIpService.GeoLocation second = geo.locate("203.0.113.7");

        assertThat(first.countryCode()).isEqualTo("JP");
        assertThat(first.detected()).isTrue();
        assertThat(second.countryCode()).isEqualTo("JP");
        // 캐시 덕분에 두 번째 호출은 외부 서비스를 다시 부르지 않아요.
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void 사설망_주소는_외부에_보내지_않고_기본_나라를_쓴다() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        GeoIpService geo = service(startServer(calls), true);

        GeoIpService.GeoLocation location = geo.locate("127.0.0.1");

        assertThat(location.countryCode()).isEqualTo("KR");
        assertThat(location.detected()).isFalse();
        assertThat(calls.get()).isZero();
    }

    @Test
    void 외부_서비스가_실패하면_기본_나라로_답한다() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        GeoIpService geo = service(startServer(calls), true);

        GeoIpService.GeoLocation location = geo.locate("203.0.113.8");

        assertThat(location.countryCode()).isEqualTo("KR");
        assertThat(location.detected()).isFalse();
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void 설정으로_끄면_외부_서비스를_아예_부르지_않는다() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        GeoIpService geo = service(startServer(calls), false);

        GeoIpService.GeoLocation location = geo.locate("203.0.113.7");

        assertThat(location.countryCode()).isEqualTo("KR");
        assertThat(location.detected()).isFalse();
        assertThat(calls.get()).isZero();
    }

    @Test
    void IP가_아닌_글자는_외부에_보내지_않는다() {
        GeoIpService geo = service("https://ipwho.is/", true);

        GeoIpService.GeoLocation location = geo.locate("localhost");

        assertThat(location.ip()).isEmpty();
        assertThat(location.countryCode()).isEqualTo("KR");
        assertThat(location.detected()).isFalse();
    }
}
