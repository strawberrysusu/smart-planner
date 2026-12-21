package com.planner.config;

import com.planner.auth.GoogleLoginConfig;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GoogleBrowserPolicyTests {
    private MockHttpServletResponse page(boolean enabled) throws Exception {
        GoogleLoginConfig config = mock(GoogleLoginConfig.class);
        when(config.enabled()).thenReturn(enabled);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/");
        MockHttpServletResponse response = new MockHttpServletResponse();
        new SecurityHeadersFilter(config).doFilter(request, response, new MockFilterChain());
        return response;
    }

    @Test void disabledKeepsTheOriginalSameOriginPolicy() throws Exception {
        var response = page(false);
        assertThat(response.getHeader("Content-Security-Policy")).isEqualTo(SecurityHeadersFilter.CONTENT_SECURITY_POLICY)
                .doesNotContain("google.com");
        assertThat(response.containsHeader("Cross-Origin-Opener-Policy")).isFalse();
    }

    @Test void enabledPermitsOnlyOfficialGisResourcesAndPreservesFrameProtection() throws Exception {
        var response = page(true);
        assertThat(response.getHeader("Content-Security-Policy")).contains(
                "script-src 'self' https://accounts.google.com/gsi/client;",
                "style-src 'self' 'nonce-", "' https://accounts.google.com/gsi/style;",
                "style-src-attr 'unsafe-hashes' 'sha256-qhuPdMIyitsie5l+rVqi1rLMM5kKX8GH2i6ece7IvkY='",
                "connect-src 'self' https://accounts.google.com/gsi/ https://www.googleapis.com/calendar/v3/calendars/primary/events;",
                "frame-src 'self' https://accounts.google.com/gsi/",
                "form-action 'self'", "frame-ancestors 'none'")
                .doesNotContain("unsafe-inline", "unsafe-eval", "*");
        assertThat(response.getHeader("Cross-Origin-Opener-Policy")).isEqualTo("same-origin-allow-popups");
        assertThat(response.getHeader("X-Frame-Options")).isEqualTo("DENY");
    }
}
