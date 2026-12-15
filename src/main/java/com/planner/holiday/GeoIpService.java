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

@Service
public class GeoIpService {

    private static final Logger log = LoggerFactory.getLogger(GeoIpService.class);

    private static final Duration SUCCESS_TTL = Duration.ofHours(24);
    private static final Duration FAILURE_TTL = Duration.ofMinutes(10);

    private static final int MAX_CACHED_IPS = 4096;

    private static final Pattern IPV4 = Pattern.compile(
            "^(25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]?\\d)(\\.(25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]?\\d)){3}$");
    private static final Pattern IPV6 = Pattern.compile("^[0-9a-fA-F:.]+$");

    private final boolean enabled;
    private final String endpoint;
    private final String defaultCountry;
    private final Duration timeout;
    private final JsonMapper json;
    private final HttpClient http;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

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
            Thread.currentThread().interrupt();
            return fallback(ip);
        } catch (IOException | RuntimeException e) {
            log.debug("IP 국가 조회에 실패해 기본 나라를 사용합니다: {}", e.getClass().getSimpleName());
            return fallback(ip);
        }
    }

    private GeoLocation fallback(String ip) {
        return new GeoLocation(ip, defaultCountry, false);
    }

    private static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String ip = raw.strip();
        if (ip.startsWith("[") && ip.endsWith("]")) {
            ip = ip.substring(1, ip.length() - 1);
        }
        int zone = ip.indexOf('%');
        if (zone >= 0) {
            ip = ip.substring(0, zone);
        }
        boolean literal = IPV4.matcher(ip).matches()
                || (ip.indexOf(':') >= 0 && IPV6.matcher(ip).matches());
        if (!literal) {
            return null;
        }
        try {
            return InetAddress.getByName(ip).getHostAddress();
        } catch (UnknownHostException e) {
            return null;
        }
    }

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
                int first = bytes[0] & 0xff;
                int second = bytes[1] & 0xff;
                return first == 100 && second >= 64 && second <= 127;
            }
            if (bytes.length == 16) {
                return (bytes[0] & 0xfe) == 0xfc;
            }
            return false;
        } catch (UnknownHostException e) {
            return true;
        }
    }

    public record GeoLocation(String ip, String countryCode, boolean detected) {
    }

    private record CacheEntry(GeoLocation location, Instant expiresAt) {
    }
}
