// ====================================================================================
// 이 파일 한눈에 보기: GeoIpService.java
// ====================================================================================
// [한마디로] 접속한 사람의 IP 주소를 무료 IP 위치 서비스(ipwho.is)에 물어보고 나라 코드를 받아 와요.
// 식당으로 치면 손님의 여권을 보고 어느 나라 손님인지 적어 두는 접수 담당이에요.
// [왜 필요한가요] 나라마다 공휴일이 달라서, 화면에 빨간 날을 그리기 전에 나라를 알아야 해요.
// [사이트에서 언제 실행되나요] GET /api/holidays 요청이 올 때 HolidayController 가 locate 를 불러요.
// [주의] IP 주소를 외부 서비스에 보내는 일이라서, 서버 설정(planner.geo.enabled)으로 끌 수 있게 했어요.
// 같은 IP 는 24시간 동안 기억해서 매 요청마다 외부에 묻지 않아요.
// ====================================================================================

package com.planner.holiday;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// 접속 IP 로 나라 코드를 찾는 담당이에요.
// 외부 서비스가 느리거나 실패해도 달력은 그대로 보여야 하므로, 실패하면 기본 나라(한국)를 돌려줘요.
@Service
public class GeoIpService {

    private static final Logger log = LoggerFactory.getLogger(GeoIpService.class);

    // 성공한 조회는 하루, 실패한 조회는 10분 동안 기억해요. 실패를 오래 기억하면 서비스가 회복된 뒤에도
    // 기본 나라가 계속 보이기 때문이에요.
    private static final Duration SUCCESS_TTL = Duration.ofHours(24);
    private static final Duration FAILURE_TTL = Duration.ofMinutes(10);

    // 너무 많은 IP 를 메모리에 쌓지 않도록 이 수를 넘으면 한 번 비워요. (작은 운영 서버 기준)
    private static final int MAX_CACHED_IPS = 4096;

    // IPv4 주소 모양이에요. "001.2.3.4"처럼 애매한 값은 통과시키지 않아요.
    private static final Pattern IPV4 = Pattern.compile(
            "^(25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]?\\d)(\\.(25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]?\\d)){3}$");
    // IPv6 주소 모양이에요. 콜론이 꼭 들어가야 해서 "localhost" 같은 글자 이름은 통과하지 않아요.
    private static final Pattern IPV6 = Pattern.compile("^[0-9a-fA-F:.]+$");

    private final boolean enabled;
    private final String endpoint;
    private final String defaultCountry;
    private final Duration timeout;
    private final JsonMapper json;
    private final HttpClient http;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    // 설정 값은 application.properties 에서 읽어요.
    // - planner.geo.enabled: false 면 외부 서비스를 부르지 않고 기본 나라만 써요 (테스트/사내망).
    // - planner.geo.endpoint: IP 뒤에 붙일 주소예요. 기본은 https://ipwho.is/.
    // - planner.geo.default-country: 나라를 모를 때 쓸 두 글자 코드예요. 기본 KR.
    // - planner.geo.timeout: 외부 서비스가 늦을 때 기다리는 최대 시간이에요. 기본 3초.
    public GeoIpService(@Value("${planner.geo.enabled:true}") boolean enabled,
            @Value("${planner.geo.endpoint:https://ipwho.is/}") String endpoint,
            @Value("${planner.geo.default-country:KR}") String defaultCountry,
            @Value("${planner.geo.timeout:3s}") Duration timeout,
            JsonMapper json) {
        this.enabled = enabled;
        this.endpoint = endpoint.endsWith("/") ? endpoint : endpoint + "/";
        String cleanDefault = defaultCountry == null ? "" : defaultCountry.strip().toUpperCase(Locale.ROOT);
        this.defaultCountry = cleanDefault.length() == 2 ? cleanDefault : "KR";
        this.timeout = timeout;
        this.json = json;
        this.http = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    // 접속 IP 로 나라를 찾아요. 돌려주는 detected 가 false 면 "외부 조회를 못 했거나 사설 IP"라는 뜻이에요.
    public GeoLocation locate(String remoteAddress) {
        String ip = normalize(remoteAddress);
        if (ip == null) {
            return fallback("");
        }
        if (!enabled || isLocal(ip)) {
            return fallback(ip);
        }
        CacheEntry cached = cache.get(ip);
        if (cached != null && cached.expiresAt().isAfter(Instant.now())) {
            return cached.location();
        }
        GeoLocation found = query(ip);
        if (cache.size() >= MAX_CACHED_IPS) {
            cache.clear();
        }
        Duration ttl = found.detected() ? SUCCESS_TTL : FAILURE_TTL;
        cache.put(ip, new CacheEntry(found, Instant.now().plus(ttl)));
        return found;
    }

    // 외부 서비스에 IP 를 보내고 country_code 를 읽어요.
    private GeoLocation query(String ip) {
        try {
            URI uri = URI.create(endpoint + ip + "?fields=success,country_code");
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(timeout)
                    .header("Accept", "application/json")
                    .header("User-Agent", "smart-planner/1.0")
                    .GET()
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                return fallback(ip);
            }
            JsonNode root = json.readTree(response.body());
            if (!root.path("success").asBoolean(false)) {
                return fallback(ip);
            }
            String code = root.path("country_code").asString("").strip().toUpperCase(Locale.ROOT);
            if (code.length() != 2) {
                return fallback(ip);
            }
            return new GeoLocation(ip, code, true);
        } catch (InterruptedException e) {
            // 인터럽트 신호는 지우지 않고 다시 남겨 둬요. (자바의 예절)
            Thread.currentThread().interrupt();
            return fallback(ip);
        } catch (IOException | RuntimeException e) {
            // IP 주소 자체는 로그에 남기지 않아요. 개인 정보를 서버 기록에 쌓지 않기 위해서예요.
            log.debug("IP 국가 조회에 실패해 기본 나라를 사용합니다: {}", e.getClass().getSimpleName());
            return fallback(ip);
        }
    }

    private GeoLocation fallback(String ip) {
        return new GeoLocation(ip, defaultCountry, false);
    }

    // 요청에서 받은 주소를 IP 글자로 다듬어요. IP 가 아니면 null 을 돌려줘요.
    private static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String ip = raw.strip();
        if (ip.startsWith("[") && ip.endsWith("]")) {
            ip = ip.substring(1, ip.length() - 1);
        }
        // IPv6 의 "%eth0" 같은 구역 표시는 주소 계산에 필요 없어서 떼어요.
        int zone = ip.indexOf('%');
        if (zone >= 0) {
            ip = ip.substring(0, zone);
        }
        // 점이 있으면 IPv4, 콜론이 있으면 IPv6 로만 통과시켜요. 그래야 글자 이름을 DNS 로 풀지 않아요.
        boolean literal = IPV4.matcher(ip).matches()
                || (ip.indexOf(':') >= 0 && IPV6.matcher(ip).matches());
        if (!literal) {
            return null;
        }
        try {
            // InetAddress 는 "::ffff:1.2.3.4" 같은 IPv4-mapped 주소도 "1.2.3.4"로 다듬어 줘요.
            return InetAddress.getByName(ip).getHostAddress();
        } catch (UnknownHostException e) {
            return null;
        }
    }

    // 사설망·루프백처럼 인터넷에서 온 것이 아닌 주소인지 확인해요.
    // 개발 PC(127.0.0.1)나 서버 내부 주소를 외부 서비스에 보내지 않기 위해서예요.
    private static boolean isLocal(String ip) {
        try {
            InetAddress address = InetAddress.getByName(ip);
            if (address.isAnyLocalAddress()
                    || address.isLoopbackAddress()
                    || address.isLinkLocalAddress()
                    || address.isSiteLocalAddress()
                    || address.isMulticastAddress()) {
                return true;
            }
            byte[] bytes = address.getAddress();
            if (bytes.length == 4) {
                // 100.64.0.0/10 은 통신사 내부망(CGNAT)이라 공인 IP 처럼 보여도 밖에서 오지 않았어요.
                int first = bytes[0] & 0xff;
                int second = bytes[1] & 0xff;
                return first == 100 && second >= 64 && second <= 127;
            }
            if (bytes.length == 16) {
                // fc00::/7 은 IPv6 사설 주소(Unique Local Address)예요.
                return (bytes[0] & 0xfe) == 0xfc;
            }
            return false;
        } catch (UnknownHostException e) {
            return true;
        }
    }

    // 조회 결과 한 건이에요. countryCode 는 두 글자(예: "JP")이고, detected 는 외부 조회 성공 여부예요.
    public record GeoLocation(String ip, String countryCode, boolean detected) {
    }

    // 캐시에 담아 둘 값이에요. expiresAt 이 지나면 다시 물어봐요.
    private record CacheEntry(GeoLocation location, Instant expiresAt) {
    }
}
