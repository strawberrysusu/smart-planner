package com.planner.config;

import java.io.IOException;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.planner.auth.GoogleLoginConfig;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 모든 답(화면 파일, API, 오류 화면)에 "브라우저야, 이렇게 조심해 줘" 하는 머리글(헤더)을 붙인다.
// 화면 파일이든 API 든 같은 서버가 보내므로 여기 한 곳에서 붙인다
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityHeadersFilter extends OncePerRequestFilter {

    private final GoogleLoginConfig googleLogin;

    public SecurityHeadersFilter(GoogleLoginConfig googleLogin) {
        this.googleLogin = googleLogin;
    }

    // 기본값은 기존 self-only 정책. Google을 사용할 때에도 GIS에 필요한 경로만 허용한다.
    public static final String CONTENT_SECURITY_POLICY = contentPolicy(false);
    static final String GOOGLE_CONTENT_SECURITY_POLICY = contentPolicy(true);

    private static String contentPolicy(boolean google) {
        String gsi = " https://accounts.google.com/gsi/";
        return String.join("; ", "default-src 'self'",
                "script-src 'self'" + (google ? gsi + "client" : ""),
                "style-src 'self'" + (google ? gsi + "style" : ""),
                "img-src 'self' data:", "font-src 'self'",
                "connect-src 'self'" + (google ? gsi : ""),
                "object-src 'none'", "base-uri 'self'", "form-action 'self'", "frame-ancestors 'none'")
                + (google ? "; frame-src 'self'" + gsi : "");
    }

    // https 로 들어온 요청에만 붙인다. "앞으로 1년 동안 이 주소는 https 로만 열어라" 라는 뜻이다
    public static final String STRICT_TRANSPORT_SECURITY = "max-age=31536000";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // 브라우저가 파일 종류를 멋대로 짐작하지 않게 한다 (글자 파일을 스크립트로 실행하는 일 막기)
        response.setHeader("X-Content-Type-Options", "nosniff");
        // 다른 사이트가 우리 화면을 투명하게 겹쳐 놓고 클릭을 가로채는 일 막기 (오래된 브라우저용, 새 브라우저는 CSP 의 frame-ancestors)
        response.setHeader("X-Frame-Options", "DENY");
        // 다른 사이트로 넘어갈 때 우리 주소 전체가 아니라 사이트 이름만 알려 준다
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        boolean google = googleLogin.enabled();
        response.setHeader("Content-Security-Policy", google ? GOOGLE_CONTENT_SECURITY_POLICY : CONTENT_SECURITY_POLICY);
        if (google) response.setHeader("Cross-Origin-Opener-Policy", "same-origin-allow-popups");

        // API 의 답(내 일정, 이메일, 팀원 일정 같은 개인 정보)은 브라우저가 디스크에 저장해 두지 않게 한다.
        // 학원 PC 처럼 여럿이 쓰는 컴퓨터에서 로그아웃한 뒤에도 캐시 파일에 남는 일을 막는다 (독립 리뷰 A8·D14).
        // 화면 파일(/assets/, index.html)은 따로 정한 대로 둔다
        if (request.getRequestURI().startsWith("/api/")) {
            response.setHeader("Cache-Control", "no-store");
        }

        // request.isSecure() 는 nginx 가 붙여 준 X-Forwarded-Proto: https 를 보고 true 가 된다
        // (application-prod.properties 의 server.request.header.forwarded.strategy 설정 덕분).
        // 내 PC 의 http://localhost 에는 붙이지 않는다. 붙이면 브라우저가 localhost 를 https 로만 열려고 한다
        if (request.isSecure()) {
            response.setHeader("Strict-Transport-Security", STRICT_TRANSPORT_SECURITY);
        }

        chain.doFilter(request, response);
    }

    // 오류가 나서 스프링이 오류 화면을 다시 만들 때(오류 처리용 두 번째 처리)에도 머리글을 다시 붙인다
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

}
