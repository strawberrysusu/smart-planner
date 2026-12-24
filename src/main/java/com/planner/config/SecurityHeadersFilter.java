package com.planner.config;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Set;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.planner.auth.GoogleLoginConfig;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityHeadersFilter extends OncePerRequestFilter {

    private final GoogleLoginConfig googleLogin;

    public SecurityHeadersFilter(GoogleLoginConfig googleLogin) {
        this.googleLogin = googleLogin;
    }

    public static final String CONTENT_SECURITY_POLICY = contentPolicy(false);
    static final String GOOGLE_CONTENT_SECURITY_POLICY = contentPolicy(true);
    static final String STYLE_NONCE = SecurityHeadersFilter.class.getName() + ".styleNonce";
    private static final Set<String> APP_PAGES = Set.of("/", "/index.html", "/calendar", "/calendar/", "/task", "/task/",
            "/oauth/naver", "/oauth/kakao",
            "/kokedama", "/kokedama/", "/moss-ball", "/moss-ball/", "/shop", "/shop/", "/showcase", "/showcase/");
    // GIS 기본 버튼의 SVG <g>에 있는 clip-path 한 속성의 SHA-256. 로고 변경 시 공식 SDK로 다시 확인한다.
    private static final String GIS_LOGO_STYLE = "; style-src-attr 'unsafe-hashes' 'sha256-qhuPdMIyitsie5l+rVqi1rLMM5kKX8GH2i6ece7IvkY='";
    private static final SecureRandom RANDOM = new SecureRandom();

    private static String contentPolicy(boolean google) {
        String gsi = " https://accounts.google.com/gsi/";
        return String.join("; ", "default-src 'self'",
                "script-src 'self'" + (google ? gsi + "client" : ""),
                "style-src 'self'" + (google ? gsi + "style" : ""),
                "img-src 'self' data:", "font-src 'self'",
                "connect-src 'self'" + (google ? gsi + " https://www.googleapis.com/calendar/v3/calendars/primary/events" : ""),
                "object-src 'none'", "base-uri 'self'", "form-action 'self'", "frame-ancestors 'none'")
                + (google ? "; frame-src 'self'" + gsi : "");
    }

    public static final String STRICT_TRANSPORT_SECURITY = "max-age=31536000";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        boolean callback = request.getRequestURI().startsWith("/oauth/");
        response.setHeader("Referrer-Policy", callback ? "no-referrer" : "strict-origin-when-cross-origin");
        boolean google = googleLogin.enabled();
        String policy = google ? GOOGLE_CONTENT_SECURITY_POLICY : CONTENT_SECURITY_POLICY;
        if (google && APP_PAGES.contains(request.getRequestURI())) {
            byte[] bytes = new byte[18];
            RANDOM.nextBytes(bytes);
            String nonce = Base64.getEncoder().encodeToString(bytes);
            request.setAttribute(STYLE_NONCE, nonce);
            policy = policy.replace("style-src 'self'", "style-src 'self' 'nonce-" + nonce + "'") + GIS_LOGO_STYLE;
        }
        response.setHeader("Content-Security-Policy", policy);
        if (google) response.setHeader("Cross-Origin-Opener-Policy", "same-origin-allow-popups");

        if (callback || request.getRequestURI().startsWith("/api/")) {
            response.setHeader("Cache-Control", "no-store");
        }

        if (request.isSecure()) {
            response.setHeader("Strict-Transport-Security", STRICT_TRANSPORT_SECURITY);
        }

        chain.doFilter(request, response);
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

}
