package com.planner.auth;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
final class SettingsGoogleIdentity {
    private final GoogleLoginConfig config;
    private final GoogleNonceStore nonces;
    private final GoogleCredentialVerifier verifier;
    private final GoogleIdentityRepository identities;

    SettingsGoogleIdentity(GoogleLoginConfig config, GoogleNonceStore nonces, GoogleCredentialVerifier verifier,
            GoogleIdentityRepository identities) {
        this.config = config;
        this.nonces = nonces;
        this.verifier = verifier;
        this.identities = identities;
    }

    String clientId() {
        return config.clientId();
    }

    VerifiedGoogleIdentity verify(LoginSession.Principal actor, String credential, String preparedNonce) {
        if (!config.enabled()) return null;
        try {
            var expected = nonces.takeReauth(actor.session(), actor.userId(), preparedNonce);
            var identity = verifier.verify(credential);
            nonces.match(expected, identity.nonce());
            return identity;
        } catch (ResponseStatusException failure) {
            if (failure.getStatusCode() == HttpStatus.UNAUTHORIZED) return null;
            throw failure;
        }
    }

    boolean matches(LoginSession.Principal actor, VerifiedGoogleIdentity identity) {
        if (identity == null) return false;
        // 이메일 일치나 다른 아이디와의 연동만으로 설정 권한을 주지 않는다.
        return identities.findOwner(GoogleAccountService.subjectKey(identity.subject()))
                .filter(user -> actor.userId().equals(user.getId()) && actor.version() == user.getSessionVersion())
                .isPresent();
    }
}
