package com.planner.auth;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.KeySourceException;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jwt.proc.BadJWTException;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import com.planner.common.RuleException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class SocialProviderClient {
    private static final String NAVER = "https://nid.naver.com";
    private static final String KAKAO = "https://kauth.kakao.com";
    private static final String KAKAO_USER = "https://kapi.kakao.com/v2/user/me";
    private static final int MAX_RESPONSE = 65_536;
    private final Map<String, Provider> providers;
    private final Clock clock;
    private final JsonMapper json;
    private final ConnectionFactory connections;

    @FunctionalInterface
    interface ConnectionFactory {
        HttpURLConnection open(URL endpoint) throws IOException;
    }

    private record Provider(String issuer, String base, String clientId, String secret, JWKSource<SecurityContext> keys) {
        @Override public String toString() { return issuer; }
    }

    @Autowired
    public SocialProviderClient(@Value("${NAVER_CLIENT_ID:}") String naverId,
            @Value("${NAVER_CLIENT_SECRET:}") String naverSecret,
            @Value("${KAKAO_REST_API_KEY:}") String kakaoId,
            @Value("${KAKAO_CLIENT_SECRET:}") String kakaoSecret,
            @Value("${KAKAO_ADMIN_KEY:}") String adminKey,
            @Value("${KAKAO_APP_ID:}") String appId, Clock clock, JsonMapper json) throws IOException {
        this(naverId, naverSecret, !adminKey.isBlank() && appId.matches("[1-9][0-9]*") ? kakaoId : "",
                kakaoSecret, clock, json,
                url -> (HttpURLConnection) url.openConnection(),
                remoteKeys(NAVER + "/oauth2/jwks"), remoteKeys(KAKAO + "/.well-known/jwks.json"));
    }

    SocialProviderClient(String naverId, String naverSecret, String kakaoId, String kakaoSecret, Clock clock,
            JsonMapper json, ConnectionFactory connections, JWKSource<SecurityContext> naverKeys,
            JWKSource<SecurityContext> kakaoKeys) {
        providers = Map.of("naver", new Provider(NAVER, NAVER + "/oauth2", naverId, naverSecret, naverKeys),
                "kakao", new Provider(KAKAO, KAKAO + "/oauth", kakaoId, kakaoSecret, kakaoKeys));
        this.clock = clock;
        this.json = json;
        this.connections = connections;
    }

    private static JWKSource<SecurityContext> remoteKeys(String url) throws IOException {
        return JWKSourceBuilder.<SecurityContext>create(URI.create(url).toURL(),
                new DefaultResourceRetriever(2000, 3000, MAX_RESPONSE) {
                    @Override protected HttpURLConnection openHTTPConnection(URL endpoint) throws IOException {
                        var connection = super.openHTTPConnection(endpoint);
                        connection.setInstanceFollowRedirects(false);
                        return connection;
                    }
                }).cache(Duration.ofHours(1).toMillis(), 3500).refreshAheadCache(false)
                .rateLimited(Duration.ofSeconds(30).toMillis()).build();
    }

    boolean enabled(String provider) {
        Provider p = provider == null ? null : providers.get(provider);
        return p != null && !p.clientId.isBlank() && !p.secret.isBlank();
    }

    String authorize(String provider, String redirectUri, String state, String verifier) {
        Provider p = require(provider, state, verifier);
        return p.base + "/authorize?response_type=code&scope=openid&client_id=" + encode(p.clientId)
                + "&redirect_uri=" + encode(redirectUri) + "&state=" + encode(state)
                + "&code_challenge_method=S256&code_challenge=" + digest(verifier) + "&nonce=" + nonce(provider, verifier);
    }

    String exchange(String provider, String redirectUri, String state, String verifier, String code) {
        Provider p = require(provider, state, verifier);
        if (code == null || code.isBlank() || code.length() > 4096) throw invalid();
        String form = "grant_type=authorization_code&client_id=" + encode(p.clientId)
                + "&client_secret=" + encode(p.secret) + "&redirect_uri=" + encode(redirectUri)
                + "&code=" + encode(code) + "&code_verifier=" + encode(verifier);
        try {
            JsonNode tokens = post(p.base + "/token", form, null);
            JsonNode token = tokens.path("id_token");
            if (!token.isString() || token.asString().length() > 16_384) throw invalid();
            SignedJWT jwt = SignedJWT.parse(token.asString());
            if (!JWSAlgorithm.RS256.equals(jwt.getHeader().getAlgorithm()) || jwt.getHeader().getKeyID() == null
                    || jwt.getHeader().getKeyID().isBlank()) throw invalid();
            var processor = new DefaultJWTProcessor<SecurityContext>();
            processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, p.keys));
            String nonce = nonce(provider, verifier);
            processor.setJWTClaimsSetVerifier((claims, context) -> validate(claims, p, nonce));
            String subject = processor.process(jwt, null).getSubject();
            if ("kakao".equals(provider)) verifyKakaoUser(tokens.path("access_token"), subject);
            return subject;
        } catch (RuleException e) {
            throw e;
        } catch (KeySourceException | IOException e) {
            throw unavailable();
        } catch (ParseException | JOSEException | BadJOSEException | RuntimeException e) {
            throw invalid();
        }
    }

    private void verifyKakaoUser(JsonNode access, String subject) throws IOException {
        if (!access.isString() || access.asString().length() > 4096
                || !access.asString().matches("[A-Za-z0-9._~+/-]+=*")) throw invalid();
        // 카카오는 최초 연결 후 24시간 안에 사용자 정보를 조회해야 연결을 유지한다.
        JsonNode id = post(KAKAO_USER, "property_keys=" + encode("[\"id\"]"), access.asString()).path("id");
        if (!id.isIntegralNumber() || !id.canConvertToLong() || id.longValue() <= 0
                || !Long.toString(id.longValue()).equals(subject)) throw invalid();
    }

    private JsonNode post(String endpoint, String body, String bearer) throws IOException {
        byte[] form = body.getBytes(StandardCharsets.UTF_8);
        HttpURLConnection connection = connections.open(URI.create(endpoint).toURL());
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(2000);
            connection.setReadTimeout(3000);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8");
            connection.setRequestProperty("Accept", "application/json");
            if (bearer != null) connection.setRequestProperty("Authorization", "Bearer " + bearer);
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(form.length);
            try (var out = connection.getOutputStream()) {
                out.write(form);
            }
            int status = connection.getResponseCode();
            if (status == 429 || status >= 500) throw unavailable();
            if (status != 200) throw invalid();
            try (var in = connection.getInputStream()) {
                byte[] data = in.readNBytes(MAX_RESPONSE + 1);
                if (data.length > MAX_RESPONSE) throw invalid();
                var response = json.readTree(data);
                if (!response.isObject() || response.has("error")) throw invalid();
                return response;
            }
        } finally {
            connection.disconnect();
        }
    }

    private void validate(JWTClaimsSet claims, Provider p, String nonce) throws BadJWTException {
        var now = clock.instant();
        Date issued = claims.getIssueTime(), expires = claims.getExpirationTime(), notBefore = claims.getNotBeforeTime();
        Object azp = claims.getClaim("azp");
        String subject = claims.getSubject();
        if (!p.issuer.equals(claims.getIssuer()) || !List.of(p.clientId).equals(claims.getAudience())
                || (azp != null && !p.clientId.equals(azp)) || !nonce.equals(claims.getClaim("nonce"))
                || issued == null || expires == null || !expires.after(issued) || !expires.toInstant().isAfter(now)
                || issued.toInstant().isAfter(now.plusSeconds(60)) || issued.toInstant().isBefore(now.minusSeconds(600))
                || (notBefore != null && notBefore.toInstant().isAfter(now.plusSeconds(60)))
                || subject == null || !subject.matches("[\\x21-\\x7e]{1,255}")) {
            throw new BadJWTException("Invalid login");
        }
    }

    private Provider require(String provider, String state, String verifier) {
        if (!enabled(provider)) throw unavailable();
        if (state == null || state.isBlank() || verifier == null || !verifier.matches("[a-zA-Z0-9._~-]{43,128}")) {
            throw invalid();
        }
        return providers.get(provider);
    }

    private static String nonce(String provider, String verifier) {
        // 각 요청의 비공개 PKCE 난수를 사용하되 공개된 code_challenge와 다른 값을 쓴다.
        return digest("oidc:" + provider + ":" + verifier);
    }

    private static String digest(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static RuleException invalid() {
        return new RuleException(HttpStatus.UNAUTHORIZED, "로그인 정보를 확인할 수 없어요. 다시 시도해 주세요.");
    }

    private static RuleException unavailable() {
        return new RuleException(HttpStatus.SERVICE_UNAVAILABLE, "지금은 이 로그인 방법을 사용할 수 없어요. 잠시 후 다시 시도해 주세요.");
    }
}
