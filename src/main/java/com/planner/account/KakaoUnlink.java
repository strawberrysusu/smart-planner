package com.planner.account;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

@Component
class KakaoUnlink {
    private static final Logger log = LoggerFactory.getLogger(KakaoUnlink.class);
    private final String adminKey;
    private final JsonMapper json;
    private final HttpClient http;

    record Target(byte[] subject) {
        @Override public String toString() { return "KakaoUnlink.Target [redacted]"; }
    }

    @Autowired
    KakaoUnlink(@Value("${KAKAO_ADMIN_KEY:}") String adminKey, JsonMapper json) {
        this(adminKey, json, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
    }

    KakaoUnlink(String adminKey, JsonMapper json, HttpClient http) {
        this.adminKey = adminKey;
        this.json = json;
        this.http = http;
    }

    // 유예 기간 중 복구와 DB 롤백을 고려해 최종 삭제 커밋 뒤에만 요청한다.
    @TransactionalEventListener
    public void afterDeletion(Target target) {
        String id = new String(target.subject(), StandardCharsets.US_ASCII);
        if (!adminKey.isBlank() && id.matches("[1-9][0-9]{0,18}")) {
            try {
                var request = HttpRequest.newBuilder(URI.create("https://kapi.kakao.com/v1/user/unlink"))
                        .timeout(Duration.ofSeconds(3))
                        .header("Authorization", "KakaoAK " + adminKey)
                        .header("Content-Type", "application/x-www-form-urlencoded;charset=utf-8")
                        .POST(HttpRequest.BodyPublishers.ofString("target_id_type=user_id&target_id=" + id)).build();
                for (int i = 0; i < 3; i++) {
                    try {
                        var response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
                        if (response.statusCode() >= 500 || response.statusCode() == 429) continue;
                        var body = json.readTree(response.body());
                        if (response.statusCode() == 200 && id.equals(body.path("id").asString())) return;
                        if (response.statusCode() == 400 && body.path("code").asInt(0) == -101) return;
                        break;
                    } catch (IOException unavailable) {
                        // 연결 실패는 식별자를 저장하지 않고 이번 정리 작업 안에서만 재시도한다.
                    }
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException invalidResponse) {
                // 응답이나 인증 헤더가 로그에 포함되지 않게 한다.
            }
        }
        log.warn("최종 탈퇴 후 카카오 연결 해제 실패");
    }
}
