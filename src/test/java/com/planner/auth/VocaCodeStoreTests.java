package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

import com.planner.user.User;

class VocaCodeStoreTests {
    private static final String VERIFIER = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";
    private static final String CHALLENGE = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM";
    private final Clock clock = mock(Clock.class);
    private final AuthService auth = mock(AuthService.class);
    private final PersistentLoginService devices = mock(PersistentLoginService.class);
    private final VocaCodeStore store = new VocaCodeStore(auth, devices, clock);
    private final MockHttpServletRequest request = new MockHttpServletRequest();

    private LoginSession.Principal login(String device) {
        User user = new User("test@example.com", "unused", "회원");
        when(auth.localKey(1L, 0)).thenReturn(user.ensureLocalKey());
        when(auth.findUser(1L)).thenReturn(user);
        when(clock.instant()).thenReturn(Instant.EPOCH);
        LoginSession.start(request, 1L, 0, device, 0);
        return new LoginSession.Principal(1L, 0, device, request.getSession(false), false);
    }

    @Test
    void missingBlankOrShortSecretDisablesBothEndpoints() {
        for (String secret : List.of("", " ".repeat(32), "a".repeat(31))) {
            var controller = new VocaAuthController(store, secret);
            assertThatExceptionOfType(ResponseStatusException.class)
                    .isThrownBy(() -> controller.authorize(new VocaAuthController.Authorization(null), request))
                    .satisfies(ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
            assertThatExceptionOfType(ResponseStatusException.class)
                    .isThrownBy(() -> controller.exchange(new VocaAuthController.Exchange(null, null), request))
                    .satisfies(ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        }
        verifyNoInteractions(auth, devices);
    }

    @Test
    void expiresAtExactlySixtySeconds() {
        var owner = login(null);
        String first = store.issue(owner, owner.session(), CHALLENGE);
        String second = store.issue(owner, owner.session(), CHALLENGE);
        assertThat(second).isNotEqualTo(first);
        when(clock.instant()).thenReturn(Instant.ofEpochMilli(59_999));
        assertThat(store.redeem(first, VERIFIER).nickname()).isEqualTo("회원");
        when(clock.instant()).thenReturn(Instant.ofEpochSecond(60));
        assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> store.redeem(second, VERIFIER))
                .satisfies(ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void capacityRejectsOverflowAndRecoversAfterExpiry() {
        var owner = login(null);
        for (int i = 0; i < VocaCodeStore.CAPACITY; i++) store.issue(owner, owner.session(), CHALLENGE);
        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> store.issue(owner, owner.session(), CHALLENGE))
                .satisfies(ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        when(clock.instant()).thenReturn(Instant.ofEpochSecond(60));
        assertThat(store.issue(owner, owner.session(), CHALLENGE)).hasSize(43);
    }

    @Test
    void revokedRememberedLoginInvalidatesCodeEvenIfSessionStillExists() {
        var owner = login("device");
        String code = store.issue(owner, owner.session(), CHALLENGE);
        when(devices.valid("device")).thenReturn(null);
        assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(() -> store.redeem(code, VERIFIER))
                .satisfies(ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }
}
