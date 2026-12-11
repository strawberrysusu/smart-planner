package com.planner.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.planner.user.UserRepository;
import com.planner.auth.PersistentLoginService;
import com.planner.auth.GoogleLinkGuard;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 문지기 세 명을 어느 주소 앞에, 어떤 순서로 세울지 정한다.
//
// 규칙
// - 새 API 는 반드시 /api 아래에 만든다. /api 밖에는 문지기가 없다
// - 비인증 허용 목록에는 공개 설정, 가입, 로그인과 nonce만 둔다. link 목적 nonce는 본문 검사 후 보호 경로와 같은 검사를 거친다
// - GET 요청에서는 데이터를 바꾸지 않는다. GET 은 헤더 검사를 하지 않고, 다른 사이트의 링크로 넘어와도 로그인 쿠키가 붙기 때문이다
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final UserRepository userRepository;
    private final Clock clock;
    private final PersistentLoginService devices;
    // 로그인 유지 시간 (application.properties 의 server.servlet.session.timeout = 30분).
    // 문지기 2는 "사람이 마지막으로 무언가를 한 뒤" 이 시간이 지나면 세션을 끝낸다
    private final Duration idleLimit;

    public WebConfig(UserRepository userRepository, Clock clock,
            @Value("${server.servlet.session.timeout:30m}") Duration idleLimit, PersistentLoginService devices) {
        this.userRepository = userRepository;
        this.clock = clock;
        this.devices = devices;
        this.idleLimit = idleLimit;
    }

    private static final String[] PUBLIC_AUTH = { "/api/auth/signup", "/api/auth/login", "/api/auth/google/config",
            "/api/auth/google/nonce", "/api/auth/google/login" };

    // These identity-changing requests must carry a matching foreground account, even for non-browser clients.
    private static AccountMatchInterceptor strictAccountMatch() {
        return new AccountMatchInterceptor() {
            @Override public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
                    throws Exception {
                if (request.getHeader(HEADER) == null) return accountChanged(response);
                return super.preHandle(request, response, handler);
            }
        };
    }

    @Bean
    GoogleLinkGuard googleLinkGuard() {
        var login = new LoginCheckInterceptor(userRepository, devices, clock, idleLimit);
        var account = strictAccountMatch();
        var activity = new LoginActivityInterceptor(devices, clock);
        return (request, response) -> login.preHandle(request, response, null)
                && account.preHandle(request, response, null) && activity.preHandle(request, response, null);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 1번: /api 로 시작하는 모든 요청. 바꾸는 요청에 헤더가 있는지 본다
        registry.addInterceptor(new CsrfHeaderInterceptor())
                .addPathPatterns("/api/**")
                .order(1);

        // 2번: /api 로 시작하는 모든 요청. 로그인했는지 본다(30분 동안 아무것도 안 했거나, 다른 곳에서 비밀번호가 바뀌었으면
        // 세션을 끝낸다). 가입과 로그인만 빼 준다
        registry.addInterceptor(new LoginCheckInterceptor(userRepository, devices, clock, idleLimit))
                .addPathPatterns("/api/**")
                .excludePathPatterns(PUBLIC_AUTH)
                .order(2);

        // 3번: 화면이 믿는 회원 번호(X-Planner-User)가 세션의 회원 번호와 같은지 본다 (다른 탭에서 계정이 바뀐 경우).
        // "지금 누구인지" 묻는 /api/auth/me 는 빼 준다. 엇갈렸을 때 화면이 다시 맞추려고 부르는 주소이기 때문이다
        registry.addInterceptor(strictAccountMatch()).addPathPatterns("/api/auth/google/link").order(3);
        registry.addInterceptor(new AccountMatchInterceptor())
                .addPathPatterns("/api/**")
                .excludePathPatterns(PUBLIC_AUTH).excludePathPatterns("/api/auth/me", "/api/auth/google/link")
                .order(3);

        registry.addInterceptor(new LoginActivityInterceptor(devices, clock))
                .addPathPatterns("/api/**")
                .excludePathPatterns(PUBLIC_AUTH).excludePathPatterns("/api/auth/logout")
                .order(4);
    }

    // 화면 파일을 브라우저가 얼마나 오래 저장해 두고 써도 되는지 (배포용 jar 에만 화면 파일이 들어 있다. build.gradle 참고)
    // - /assets/ 아래 파일(index-BlUIwBVI.js 같은 것)은 이름에 내용의 지문이 붙어서, 내용이 바뀌면 이름도 바뀐다.
    //   그래서 1년 동안 서버에 다시 묻지 않고 써도 된다
    // - index.html 과 나머지는 application.properties 의 no-cache 설정으로 쓸 때마다 서버에 "바뀌었나요?" 를 묻는다.
    //   파일 시각(Last-Modified)으로는 답하지 않게 해서(use-last-modified=false) 브라우저가 매번 새로 받는다.
    //   새 버전을 올리거나 예전 버전으로 되돌린 뒤 브라우저가 다른 버전의 index.html 을 붙잡고 있다가 없어진 파일을 찾는 일을 막는다
    // - API 의 답은 SecurityHeadersFilter 가 Cache-Control: no-store 를 붙인다 (브라우저가 저장하지 않음)
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**")
                .addResourceLocations("classpath:/static/assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
    }

}
