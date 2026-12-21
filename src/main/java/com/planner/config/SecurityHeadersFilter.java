// ====================================================================================
// 이 파일 한눈에 보기: SecurityHeadersFilter.java
// ====================================================================================
// [한마디로]
// 서버가 내보내는 모든 답에 "브라우저야, 이렇게 조심해 줘" 하는 안내 머리글(헤더)을 붙이는 파일이에요.
// 식당으로 치면, 내주는 음식 포장마다 "뜨거우니 조심" "이 용기는 재사용 금지" 같은 스티커를
// 한 곳에서 붙이는 포장 담당 직원이에요.
//
// [왜 필요한가요]
// 브라우저는 이런 안내가 없으면 가장 느슨하게 행동해요. 다른 사이트가 우리 화면을 몰래 겹쳐 놓거나,
// 엉뚱한 곳에서 불러온 스크립트가 실행되거나, 개인 정보가 담긴 답이 컴퓨터에 저장될 수 있어요.
// 화면 파일이든 API 든 같은 서버가 보내므로 이 한 곳에서 붙여요.
//
// [사이트에서 언제 실행되나요]
// 브라우저가 서버로 보내는 모든 요청마다 가장 먼저 돌아요. 문지기(인터셉터)보다도 앞이에요.
// 정상 응답이든 오류 화면이든 가리지 않아요.
//
// [앞뒤로 이어지는 파일]
// 브라우저 → 이 파일(필터) → 문지기들(WebConfig 가 세움) → 컨트롤러
// GoogleLoginConfig 에게 "Google 로그인을 쓰는 서버인가"를 물어서 안내문을 고르는 데 써요.
//
// [이 파일에 나오는 낯선 말]
// - 필터: 요청이 문지기보다도 먼저 지나가는 길목이에요. 요청과 응답에 손을 댈 수 있어요.
// - 머리글(헤더): 요청이나 응답 맨 위에 붙는 "추가 정보 줄"이에요. 이름과 값으로 되어 있어요.
// - CSP(Content-Security-Policy): "이 화면은 이 주소들에서 온 것만 불러와도 돼요"라는 안내예요.
// - HTTPS: 주고받는 내용을 암호로 감싸는 방식이에요. 주소가 https 로 시작하면 이 방식이에요.
// - 캐시: 브라우저가 받은 내용을 컴퓨터에 저장해 두고 다시 쓰는 것이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.config 폴더(패키지)에 있어요. 서버 전체에 걸린 설정을 모아 둔 곳이에요.
package com.planner.config;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - OncePerRequestFilter: "요청 하나당 딱 한 번만 도는 필터"의 뼈대 (스프링이 만들어 둠)
// - Ordered, Order: 여러 필터 중 누가 먼저 도는지 순서를 정하는 도구
// - Component: "이 클래스의 객체를 스프링이 하나 만들어서 보관해 달라"는 이름표(@Component)
// - GoogleLoginConfig: Google 로그인 설정(클라이언트 번호)을 담은 곳
// - FilterChain: 필터들이 줄지어 있는 길. 다음 차례로 넘길 때 써요
import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Set;

// 스프링이 만든 도구들이에요.
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

// 우리 프로젝트의 auth 폴더에 있는 Google 로그인 설정이에요.
import com.planner.auth.GoogleLoginConfig;

// 요청과 응답을 나타내는 도구와, 필터가 던질 수 있는 오류의 이름이에요.
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
// 요청과 응답을 나타내는 도구예요.
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 모든 답(화면 파일, API, 오류 화면)에 "브라우저야, 이렇게 조심해 줘" 하는 머리글(헤더)을 붙인다.
// 화면 파일이든 API 든 같은 서버가 보내므로 여기 한 곳에서 붙인다
//
// @Component: 스프링이 서버를 켤 때 이 클래스의 객체를 하나 만들어서 보관해 달라는 이름표예요.
// 필터를 만들어 두기만 하면 안 되고, 이렇게 스프링이 알고 있어야 길목에 세워 줘요.
// @Order(Ordered.HIGHEST_PRECEDENCE): 필터 중 가장 먼저 돌라는 표시예요(번호가 작을수록 먼저예요).
// 어느 요청이든 다른 것보다 앞서 이 머리글부터 붙이려는 거예요.
// extends OncePerRequestFilter: 요청 하나에 한 번만 도는 필터의 뼈대를 이어받아요. 우리는
// 아래 doFilterInternal 에 할 일만 적어요.
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityHeadersFilter extends OncePerRequestFilter {

    // Google 로그인을 쓰는 서버인지 알려 주는 곳이에요. 요청마다 enabled() 로 확인해서
    // 어느 안내문(CSP)을 붙일지 골라요.
    private final GoogleLoginConfig googleLogin;

    // 생성자예요. 스프링이 GoogleLoginConfig 를 넣어 줘요(주입).
    public SecurityHeadersFilter(GoogleLoginConfig googleLogin) {
        this.googleLogin = googleLogin;
    }

    // 기본값은 기존 self-only 정책. Google을 사용할 때에도 GIS에 필요한 경로만 허용한다.
    // CSP 두 벌이에요. 하나는 Google 로그인을 쓰지 않는 서버용이고, 하나는 쓰는 서버용이에요.
    // 기본은 "우리 서버(self)에서 온 것만 불러와도 돼요"예요. Google 로그인을 켠 서버에서도
    // Google 의 로그인 도구(GIS, Google Identity Services)가 쓰는 주소만 더 열어 주고 나머지는 닫아 둬요.
    public static final String CONTENT_SECURITY_POLICY = contentPolicy(false);
    static final String GOOGLE_CONTENT_SECURITY_POLICY = contentPolicy(true);
    static final String STYLE_NONCE = SecurityHeadersFilter.class.getName() + ".styleNonce";
    private static final Set<String> APP_PAGES = Set.of("/", "/index.html", "/calendar", "/calendar/", "/task", "/task/",
            "/kokedama", "/kokedama/", "/moss-ball", "/moss-ball/", "/shop", "/shop/", "/showcase", "/showcase/");
    // GIS 기본 버튼의 SVG <g>에 있는 clip-path 한 속성의 SHA-256. 로고 변경 시 공식 SDK로 다시 확인한다.
    private static final String GIS_LOGO_STYLE = "; style-src-attr 'unsafe-hashes' 'sha256-qhuPdMIyitsie5l+rVqi1rLMM5kKX8GH2i6ece7IvkY='";
    private static final SecureRandom RANDOM = new SecureRandom();

    // ------------------------------------------------------------------------------
    // contentPolicy: CSP 안내문 글자 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] "무엇을 어디서 불러와도 되는지"를 항목별로 적은 한 줄 글자를 만들어요.
    // [언제 불리나요] 위 두 상수를 만들 때 한 번씩만 불려요.
    // [받는 것] google = Google 로그인용 주소를 더 열어 줄지 (true / false)
    // [돌려주는 것] 항목들을 "; " 로 이어 붙인 글자
    //
    // 항목마다 뜻이 있어요. 모두 'self' 는 "우리 서버에서 온 것만"이에요.
    // - default-src: 따로 정하지 않은 모든 종류의 기본 규칙
    // - script-src, style-src: 스크립트(동작 코드)와 스타일(꾸밈)을 불러올 수 있는 곳
    // - img-src: 이미지. data: 는 주소 대신 글자로 박아 넣은 그림도 허용한다는 뜻
    // - font-src: 글꼴, connect-src: 화면이 서버에 요청을 보낼 수 있는 곳
    // - object-src 'none': 오래된 플러그인 같은 것은 아예 안 쓴다
    // - base-uri, form-action: 화면 안의 기준 주소와 폼 제출 주소도 우리 서버로만
    // - frame-ancestors 'none': 다른 사이트가 우리 화면을 자기 화면 안에 끼워 넣지 못하게 한다
    // - frame-src: 우리 화면 안에 끼워 넣을 수 있는 다른 화면. Google 일 때만 Google 주소를 허용
    //
    // (문법) google ? A : "" 는 "google 이 true 면 A, 아니면 빈 글자"예요. + 로 글자를 이어 붙여요.
    // String.join("; ", ...) 는 여러 글자를 "; " 를 사이에 끼워 하나로 이어 줘요.
    private static String contentPolicy(boolean google) {
        // Google 로그인 도구가 쓰는 주소의 공통 앞부분이에요. 각 항목 뒤에 client, style 같은 끝을 붙여요.
        String gsi = " https://accounts.google.com/gsi/";
        return String.join("; ", "default-src 'self'",
                "script-src 'self'" + (google ? gsi + "client" : ""),
                // 스타일, 이미지, 글꼴, 서버 요청 항목이에요. connect-src 는 Google 일 때 gsi 주소도 더해요.
                "style-src 'self'" + (google ? gsi + "style" : ""),
                "img-src 'self' data:", "font-src 'self'",
                "connect-src 'self'" + (google ? gsi + " https://www.googleapis.com/calendar/v3/calendars/primary/events" : ""),
                // 나머지는 항상 같은 닫아 두는 항목들이고, Google 일 때만 맨 끝에 frame-src 가 더해져요.
                "object-src 'none'", "base-uri 'self'", "form-action 'self'", "frame-ancestors 'none'")
                + (google ? "; frame-src 'self'" + gsi : "");
    }

    // https 로 들어온 요청에만 붙인다. "앞으로 1년 동안 이 주소는 https 로만 열어라" 라는 뜻이다
    // 31536000 은 1년을 초로 센 값이에요. (60초 x 60분 x 24시간 x 365일)
    public static final String STRICT_TRANSPORT_SECURITY = "max-age=31536000";

    // ------------------------------------------------------------------------------
    // doFilterInternal: 안내 머리글 붙이기
    // ------------------------------------------------------------------------------
    // [하는 일] 응답에 안내 머리글들을 달고, 요청을 다음 차례(문지기와 컨트롤러)로 넘겨요.
    // [언제 불리나요] 요청이 올 때마다 스프링이 불러요. 우리가 직접 부르지 않아요.
    // [받는 것] request = 요청, response = 응답, chain = 다음 차례로 넘기는 길
    // [돌려주는 것] 없어요(void). 응답에 머리글을 다는 것이 일이에요.
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // 브라우저가 파일 종류를 멋대로 짐작하지 않게 한다 (글자 파일을 스크립트로 실행하는 일 막기)
        // nosniff 는 "짐작하지 말고 서버가 말한 종류대로 다뤄라"는 뜻이에요.
        response.setHeader("X-Content-Type-Options", "nosniff");
        // 다른 사이트가 우리 화면을 투명하게 겹쳐 놓고 클릭을 가로채는 일 막기 (오래된 브라우저용, 새 브라우저는 CSP 의 frame-ancestors)
        response.setHeader("X-Frame-Options", "DENY");
        // 다른 사이트로 넘어갈 때 우리 주소 전체가 아니라 사이트 이름만 알려 준다
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        // Google 로그인을 쓰는 서버인지에 따라 안내문(CSP)을 골라 붙여요.
        // Google 을 쓰는 서버에서는 Google 로그인 팝업과 우리 화면이 서로 소통할 수 있어야 해서
        // Cross-Origin-Opener-Policy 를 same-origin-allow-popups 로 정해요.
        // 이 값은 "우리 화면이 연 팝업과는 이어 두되, 그 밖의 다른 사이트 창과는 이어지지 않게 한다"는 뜻이에요.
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

        // API 의 답(내 일정, 이메일, 팀원 일정 같은 개인 정보)은 브라우저가 디스크에 저장해 두지 않게 한다.
        // 학원 PC 처럼 여럿이 쓰는 컴퓨터에서 로그아웃한 뒤에도 캐시 파일에 남는 일을 막는다 (독립 리뷰 A8·D14).
        // 화면 파일(/assets/, index.html)은 따로 정한 대로 둔다
        // 주소가 /api/ 로 시작하면 Cache-Control: no-store("저장하지 마세요")를 붙여요.
        if (request.getRequestURI().startsWith("/api/")) {
            response.setHeader("Cache-Control", "no-store");
        }

        // request.isSecure() 는 nginx 가 붙여 준 X-Forwarded-Proto: https 를 보고 true 가 된다
        // (application-prod.properties 의 server.request.header.forwarded.strategy 설정 덕분).
        // 내 PC 의 http://localhost 에는 붙이지 않는다. 붙이면 브라우저가 localhost 를 https 로만 열려고 한다
        // (nginx 는 실제 서버 앞에서 요청을 먼저 받아 우리 서버로 넘겨 주는 프로그램이에요.)
        if (request.isSecure()) {
            response.setHeader("Strict-Transport-Security", STRICT_TRANSPORT_SECURITY);
        }

        // 머리글을 다 달았으니 다음 차례(문지기들과 컨트롤러)로 넘겨요. 이 줄이 없으면 요청이 여기서 멈춰요.
        chain.doFilter(request, response);
    }

    // shouldNotFilterErrorDispatch: 오류 화면을 만들 때도 이 필터를 돌릴지 정해요.
    // 오류가 나서 스프링이 오류 화면을 다시 만들 때(오류 처리용 두 번째 처리)에도 머리글을 다시 붙인다
    // 원래 OncePerRequestFilter 는 이 두 번째 처리에서는 건너뛰는데, false 를 돌려주면
    // "건너뛰지 않는다"는 뜻이 되어 오류 화면에도 같은 머리글이 붙어요.
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

}
