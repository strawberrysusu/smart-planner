package com.planner.auth;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Date;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.planner.common.RuleException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SocialProviderClientTests {
    private static final Instant NOW = Instant.parse("2026-12-24T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String VERIFIER = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";
    private static final String CALLBACK = "https://example.invalid/oauth/";
    private static final String STATE = "s".repeat(43);
    private static final String KAKAO_ID = "9007199254740993";
    private static final JsonMapper JSON = new JsonMapper();
    private static RSAKey naver, kakao;
    private SocialProviderClient client;
    private Stub connection;
    private Stub profile;
    private int status = 200;
    private String response;
    private String profileResponse = "{\"id\":" + KAKAO_ID + "}";

    @BeforeAll static void keys() throws Exception {
        naver = new RSAKeyGenerator(2048).keyID("same-kid").generate();
        kakao = new RSAKeyGenerator(2048).keyID("same-kid").generate();
    }

    @BeforeEach void setup() {
        client = new SocialProviderClient("test-naver", "test+secret", "test-kakao", "test+secret", CLOCK, JSON,
                url -> {
                    if (url.getHost().equals("kapi.kakao.com")) return profile = new Stub(url);
                    return connection = new Stub(url);
                },
                new ImmutableJWKSet<>(new JWKSet(naver.toPublicJWK())),
                new ImmutableJWKSet<>(new JWKSet(kakao.toPublicJWK())));
    }

    @ParameterizedTest @ValueSource(strings = {"kakao", "naver"})
    void usesOnlyOpenIdAndChecksSignedSubject(String provider) throws Exception {
        String base = provider.equals("naver") ? "https://nid.naver.com/oauth2" : "https://kauth.kakao.com/oauth";
        URI uri = URI.create(client.authorize(provider, CALLBACK + provider, STATE, VERIFIER));
        assertThat(uri.toString()).startsWith(base + "/authorize?").doesNotContain(VERIFIER, "secret");
        Map<String, String> query = params(uri.getRawQuery());
        assertThat(query).containsEntry("scope", "openid").containsEntry("response_type", "code")
                .containsEntry("state", STATE).containsEntry("client_id", "test-" + provider)
                .containsEntry("redirect_uri", CALLBACK + provider).containsEntry("code_challenge_method", "S256")
                .containsEntry("code_challenge", "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM");
        assertThat(query.get("nonce")).hasSize(43).isNotIn(query.get("code_challenge"), VERIFIER, STATE);
        signed(provider, provider.equals("naver") ? naver : kakao, claims -> {});
        assertThat(exchange(provider)).isEqualTo(provider.equals("kakao") ? KAKAO_ID : "Opaque-CaSe_ID");
        assertThat(connection.getURL().toString()).isEqualTo(base + "/token");
        assertThat(connection.getRequestMethod()).isEqualTo("POST");
        assertThat(connection.getInstanceFollowRedirects()).isFalse();
        assertThat(connection.getConnectTimeout()).isBetween(1, 3000);
        assertThat(connection.getReadTimeout()).isBetween(1, 5000);
        assertThat(connection.closed).isTrue();
        assertThat(params(connection.sent.toString(StandardCharsets.UTF_8))).containsEntry("code", "test+code=&")
                .containsEntry("client_secret", "test+secret").containsEntry("code_verifier", VERIFIER)
                .containsEntry("grant_type", "authorization_code").containsEntry("client_id", "test-" + provider)
                .containsEntry("redirect_uri", CALLBACK + provider);
        if (provider.equals("kakao")) {
            assertThat(profile.getURL().toString()).isEqualTo("https://kapi.kakao.com/v2/user/me");
            assertThat(profile.getRequestMethod()).isEqualTo("POST");
            assertThat(profile.getRequestProperty("Authorization")).isEqualTo("Bearer fixture-access");
            assertThat(profile.getInstanceFollowRedirects()).isFalse();
            assertThat(profile.closed).isTrue();
            assertThat(params(profile.sent.toString(StandardCharsets.UTF_8)))
                    .containsExactlyEntriesOf(Map.of("property_keys", "[\"id\"]"));
        } else {
            assertThat(profile).isNull();
        }
    }

    @ParameterizedTest @ValueSource(strings = {"{\"id\":9007199254740992}", "{}", "{\"id\":null}",
            "{\"id\":\"9007199254740993\"}", "{\"id\":9.007199254740993e15}"})
    void requiresTheExactNumericKakaoIdFromTheUserEndpoint(String payload) throws Exception {
        signed("kakao", kakao, claims -> {});
        profileResponse = payload;
        fails("kakao", HttpStatus.UNAUTHORIZED);
        assertThat(profile.closed).isTrue();
    }

    @Test void onlyCallsKakaoAfterValidatingBothTokens() throws Exception {
        signed("kakao", kakao, claims -> claims.claim("nonce", STATE));
        fails("kakao", HttpStatus.UNAUTHORIZED);
        assertThat(profile).isNull();
        signed("kakao", kakao, claims -> {});
        response = JSON.writeValueAsString(Map.of("id_token", JSON.readTree(response).get("id_token").asString()));
        fails("kakao", HttpStatus.UNAUTHORIZED);
        assertThat(profile).isNull();
    }

    @Test void userLookupFailureCannotFallBackToSigningInWithTheIdToken() throws Exception {
        signed("kakao", kakao, claims -> {});
        profileResponse = null;
        fails("kakao", HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(profile.closed).isTrue();
    }

    @Test void rejectsAKeyFromTheOtherProviderEvenWithTheSameKid() throws Exception {
        signed("naver", kakao, claims -> {});
        fails(HttpStatus.UNAUTHORIZED);
    }

    @Test void requiresConfiguredCredentialsAndStrongVerifierBeforeMakingAnyRequest() throws Exception {
        var disabled = new SocialProviderClient("", "test", "test", " ", "test", "123", CLOCK, JSON);
        assertThat(disabled.enabled("naver")).isFalse();
        assertThat(disabled.enabled("kakao")).isFalse();
        assertThat(client.enabled("other")).isFalse();
        assertThatThrownBy(() -> exchange("other")).isInstanceOf(RuleException.class);
        assertThatThrownBy(() -> client.exchange("naver", CALLBACK + "naver", STATE, "", "code"))
                .isInstanceOf(RuleException.class);
        assertThat(connection).isNull();
    }

    @Test void kakaoRequiresUnlinkConfigurationButNaverIsIndependent() throws Exception {
        var disabled = new SocialProviderClient("test", "test", "test", "test", " ", "123", CLOCK, JSON);
        assertThat(disabled.enabled("naver")).isTrue();
        assertThat(disabled.enabled("kakao")).isFalse();
        for (String id : new String[]{"", "0", "-1", " 1", "1.5", "wrong"}) {
            assertThat(new SocialProviderClient("", "", "test", "test", "test", id, CLOCK, JSON)
                    .enabled("kakao")).isFalse();
        }
        assertThat(new SocialProviderClient("", "", "test", "test", "test", "123", CLOCK, JSON)
                .enabled("kakao")).isTrue();
    }

    @ParameterizedTest @MethodSource("invalidClaims")
    void rejectsInvalidSignedClaims(String name, Consumer<JWTClaimsSet.Builder> change) throws Exception {
        signed("naver", naver, change);
        fails(HttpStatus.UNAUTHORIZED);
    }

    static Stream<Arguments> invalidClaims() {
        return Stream.of(claim("issuer", b -> b.issuer("https://kauth.kakao.com")),
                claim("client", b -> b.audience("test-kakao")), claim("azp", b -> b.claim("azp", "other")),
                claim("nonce missing", b -> b.claim("nonce", null)), claim("nonce", b -> b.claim("nonce", STATE)),
                claim("expired", b -> b.expirationTime(Date.from(NOW))),
                claim("iat", b -> b.issueTime(Date.from(NOW.plusSeconds(180)))),
                claim("nbf", b -> b.notBeforeTime(Date.from(NOW.plusSeconds(180)))),
                claim("subject", b -> b.subject(" ")), claim("missing expiry", b -> b.expirationTime(null)));
    }

    static Arguments claim(String name, Consumer<JWTClaimsSet.Builder> change) {
        return Arguments.of(name, change);
    }

    @ParameterizedTest @ValueSource(ints = {200, 302, 400, 429, 503})
    void providerErrorsAreRedactedAndNeverFollowed(int httpStatus) {
        status = httpStatus;
        response = "{\"error\":\"test-provider-data\",\"access_token\":\"no-id\"}";
        fails(status == 429 || status >= 500 ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.UNAUTHORIZED);
        assertThat(connection.closed).isTrue();
        assertThat(connection.getInstanceFollowRedirects()).isFalse();
    }

    @Test void noLoginOnTimeoutOversizedOrMalformedResponse() {
        response = null;
        fails(HttpStatus.SERVICE_UNAVAILABLE);
        response = "test-provider-data".repeat(5000);
        fails(HttpStatus.UNAUTHORIZED);
        response = "test-provider-data";
        fails(HttpStatus.UNAUTHORIZED);
    }

    private void fails(HttpStatus expected) {
        fails("naver", expected);
    }

    private void fails(String provider, HttpStatus expected) {
        assertThatThrownBy(() -> exchange(provider)).isInstanceOfSatisfying(RuleException.class,
                e -> assertThat(e.getStatus()).isEqualTo(expected))
                .hasNoCause().hasMessageNotContaining("test-provider-data").hasMessageNotContaining("test+secret")
                .hasMessageNotContaining(VERIFIER).hasMessageNotContaining("test+code").hasMessageNotContaining("fixture-access");
    }

    private String exchange(String provider) {
        return client.exchange(provider, CALLBACK + provider, STATE, VERIFIER, "test+code=&");
    }

    private void signed(String provider, RSAKey key, Consumer<JWTClaimsSet.Builder> change) throws Exception {
        var uri = URI.create(client.authorize(provider, CALLBACK + provider, STATE, VERIFIER));
        var claims = new JWTClaimsSet.Builder().issuer("https://" + uri.getHost())
                .subject(provider.equals("kakao") ? KAKAO_ID : "Opaque-CaSe_ID")
                .audience("test-" + provider).claim("nonce", params(uri.getRawQuery()).get("nonce"))
                .issueTime(Date.from(NOW.minusSeconds(1))).expirationTime(Date.from(NOW.plusSeconds(3600)));
        change.accept(claims);
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims.build());
        jwt.sign(new RSASSASigner(key));
        response = JSON.writeValueAsString(Map.of("id_token", jwt.serialize(), "access_token", "fixture-access"));
    }

    private static Map<String, String> params(String query) {
        return Arrays.stream(query.split("&")).map(p -> p.split("=", 2))
                .collect(Collectors.toMap(p -> p[0], p -> URLDecoder.decode(p[1], StandardCharsets.UTF_8)));
    }

    private class Stub extends HttpURLConnection {
        final ByteArrayOutputStream sent = new ByteArrayOutputStream();
        boolean closed;
        Stub(URL url) { super(url); }
        @Override public void connect() {}
        @Override public void disconnect() { closed = true; }
        @Override public boolean usingProxy() { return false; }
        @Override public int getResponseCode() { return status; }
        @Override public OutputStream getOutputStream() { return sent; }
        @Override public InputStream getInputStream() throws SocketTimeoutException {
            String payload = this == profile ? profileResponse : response;
            if (payload == null) throw new SocketTimeoutException("test-provider-data");
            return new ByteArrayInputStream(payload.getBytes(StandardCharsets.UTF_8));
        }
    }
}
