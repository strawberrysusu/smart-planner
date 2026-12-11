package com.planner.auth;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Tests use a temporary key and a fixed clock, never Google's services or real credentials. */
class GoogleSignedClaimsTests {
    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final String ID = "123456789012-localtest.apps.googleusercontent.com";
    private static final String NONCE = "n".repeat(43);
    private static RSAKey key;
    private static GoogleCredentialVerifier verifier;
    @BeforeAll static void init() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("test-key").generate();
        JWKSet keys = new JWKSet(key.toPublicJWK());
        verifier = new GoogleCredentialVerifier(new GoogleLoginConfig(ID), Clock.fixed(NOW, ZoneOffset.UTC),
                (selector, context) -> selector.select(keys));
    }
    private String fixture(Consumer<JWTClaimsSet.Builder> change) throws Exception {
        var claims = new JWTClaimsSet.Builder().issuer("https://accounts.google.com").subject("119900000000000000001")
                .audience(ID).claim("azp", ID).issueTime(Date.from(NOW.minusSeconds(2)))
                .expirationTime(Date.from(NOW.plusSeconds(3500))).claim("email_verified", true)
                .claim("email", "planner.qa@gmail.com").claim("nonce", NONCE);
        change.accept(claims);
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims.build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }
    @Test void acceptsOnlyVerifiedIdentityFromTheTrustedKey() throws Exception {
        var verified = verifier.verify(fixture(claims -> {}));
        assertThat(verified.subject()).isEqualTo("119900000000000000001");
        assertThat(verified.nonce()).isEqualTo(NONCE);
    }
    static Stream<Arguments> rejected() {
        return Stream.of(arg("issuer", b -> b.issuer("https://example.invalid")),
                arg("audience", b -> b.audience("other")), arg("multiple audiences", b -> b.audience(List.of(ID,"other"))),
                arg("authorized party", b -> b.claim("azp","other")), arg("expired", b -> b.expirationTime(Date.from(NOW))),
                arg("future issue", b -> b.issueTime(Date.from(NOW.plusSeconds(180)))),
                arg("not active yet", b -> b.notBeforeTime(Date.from(NOW.plusSeconds(180)))),
                arg("email not verified", b -> b.claim("email_verified",false)), arg("no nonce", b -> b.claim("nonce",null)));
    }
    static Arguments arg(String label, Consumer<JWTClaimsSet.Builder> change) { return Arguments.of(label, change); }
    @ParameterizedTest(name="reject: {0}") @MethodSource("rejected")
    void rejectsInvalidClaimsEvenWhenSigned(String label, Consumer<JWTClaimsSet.Builder> change) throws Exception {
        String fixture = fixture(change);
        assertThatThrownBy(() -> verifier.verify(fixture)).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode().value()).isEqualTo(401));
    }
}
