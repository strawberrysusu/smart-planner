package com.planner.auth;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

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

@Component
public class GoogleCredentialVerifier {
    private static final String JWKS = "https://www.googleapis.com/oauth2/v3/certs";
    static final int MAX_LENGTH = 16_384;
    private final GoogleLoginConfig config;
    private final Clock clock;
    private final DefaultJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();

    @Autowired
    public GoogleCredentialVerifier(GoogleLoginConfig config, Clock clock) throws IOException {
        this(config, clock, JWKSourceBuilder.<SecurityContext>create(URI.create(JWKS).toURL(),
                new DefaultResourceRetriever(2000, 3000, 65536) {
                    @Override protected HttpURLConnection openHTTPConnection(URL url) throws IOException {
                        HttpURLConnection connection = super.openHTTPConnection(url);
                        connection.setInstanceFollowRedirects(false);
                        return connection;
                    }
                }).cache(Duration.ofHours(1).toMillis(), 3500).refreshAheadCache(false)
                .rateLimited(Duration.ofSeconds(30).toMillis()).build()); // lazy: no fetch until verification
    }

    // Package-private seam for offline tests with generated RSA keys, not application configuration.
    GoogleCredentialVerifier(GoogleLoginConfig config, Clock clock, JWKSource<SecurityContext> trustedKeys) {
        this.config = config;
        this.clock = clock;
        processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, trustedKeys));
        processor.setJWTClaimsSetVerifier((claims, ignored) -> validate(claims));
    }

    public VerifiedGoogleIdentity verify(String credential) {
        if (!config.enabled() || credential == null || credential.isBlank() || credential.length() > MAX_LENGTH) throw invalid();
        try {
            SignedJWT jwt = SignedJWT.parse(credential);
            if (!JWSAlgorithm.RS256.equals(jwt.getHeader().getAlgorithm()) || jwt.getHeader().getKeyID() == null
                    || jwt.getHeader().getKeyID().isBlank()) throw invalid();
            JWTClaimsSet claims = processor.process(jwt, null);
            return new VerifiedGoogleIdentity(claims.getSubject(), claims.getStringClaim("email"), claims.getStringClaim("nonce"));
        } catch (KeySourceException unavailable) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google 인증을 잠시 사용할 수 없습니다.");
        } catch (ParseException | BadJOSEException | JOSEException | IllegalArgumentException invalidToken) {
            // Parser errors may contain input. Never log or chain them, or send the credential anywhere.
            throw invalid();
        }
    }

    private void validate(JWTClaimsSet claims) throws BadJWTException {
        String issuer = claims.getIssuer();
        List<String> aud = claims.getAudience();
        Object azp = claims.getClaim("azp");
        Instant now = clock.instant();
        Date issued = claims.getIssueTime(), expires = claims.getExpirationTime(), notBefore = claims.getNotBeforeTime();
        String subject = claims.getSubject();
        if (!("accounts.google.com".equals(issuer) || "https://accounts.google.com".equals(issuer))
                || aud == null || !aud.equals(List.of(config.clientId()))
                || (azp != null && !config.clientId().equals(azp))
                || issued == null || expires == null || !expires.after(issued) || !expires.toInstant().isAfter(now)
                || issued.toInstant().isAfter(now.plusSeconds(60)) || issued.toInstant().isBefore(now.minusSeconds(3600))
                || (notBefore != null && notBefore.toInstant().isAfter(now.plusSeconds(60)))
                || subject == null || !subject.matches("[\\x21-\\x7e]{1,255}")
                || !Boolean.TRUE.equals(claims.getClaim("email_verified"))
                || !(claims.getClaim("email") instanceof String email) || email.length() > 100 || !SignupValidator.looksLikeEmail(email)
                || !(claims.getClaim("nonce") instanceof String nonce) || nonce.length() != 43) {
            throw new BadJWTException("Invalid Google ID token");
        }
    }

    static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google 인증 정보를 확인할 수 없습니다. 다시 시도해 주세요.");
    }
}
