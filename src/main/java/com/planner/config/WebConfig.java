package com.planner.config;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.TransformedResource;

import com.planner.user.UserRepository;
import com.planner.auth.PersistentLoginService;
import com.planner.auth.SettingsProof;
import com.planner.auth.GoogleLinkGuard;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// - 새 API 는 반드시 /api 아래에 만든다. /api 밖에는 문지기가 없다
// - 로그인 예외는 공개 설정, 가입, 로그인, nonce, 별도 서버 인증을 하는 단어 학습 코드 교환이다.
//   Google 계정 연결용 nonce는 본문을 확인한 뒤 보호 경로와 같은 검사를 거친다.
// - GET 요청에서는 데이터를 바꾸지 않는다. GET 은 헤더 검사를 하지 않고, 다른 사이트의 링크로 넘어와도 로그인 쿠키가 붙기 때문이다
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final UserRepository userRepository;
    private final Clock clock;
    private final PersistentLoginService devices;
    private final Duration idleLimit;
    private final SettingsProof settingsProof;

    public WebConfig(UserRepository userRepository, Clock clock,
            @Value("${server.servlet.session.timeout:30m}") Duration idleLimit, PersistentLoginService devices, SettingsProof settingsProof) {
        this.settingsProof = settingsProof;
        this.userRepository = userRepository;
        this.clock = clock;
        this.devices = devices;
        this.idleLimit = idleLimit;
    }

    private static final String[] PUBLIC_AUTH = { "/api/auth/password-reset/config",
            "/api/auth/password-reset/request", "/api/auth/password-reset/confirm",
            "/api/auth/email-login/config", "/api/auth/email-login/request", "/api/auth/email-login/verify",
            "/api/auth/signup", "/api/auth/signup/verify", "/api/auth/login", "/api/auth/mail-outbox",
            "/api/auth/google/config",
            "/api/auth/google/nonce", "/api/auth/google/login", "/api/auth/google/confirm", "/api/auth/google/signup",
            "/api/auth/google/choose", "/api/auth/google/connect", "/api/auth/voca/exchange" };

    private static final String[] STRICT_ACCOUNT = { "/api/reauth", "/api/reauth/email", "/api/auth/google/link", "/api/auth/google/link/confirm",
            "/api/auth/local-key", "/api/auth/voca/authorize",
            "/api/calendar/account-summary", "/api/auth/google/pair", "/api/auth/google/unpair",
            "/api/account", "/api/account/**" };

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
        registry.addInterceptor(new CsrfHeaderInterceptor())
                .addPathPatterns("/api/**")
                .order(1);

        registry.addInterceptor(new LoginCheckInterceptor(userRepository, devices, clock, idleLimit))
                .addPathPatterns("/api/**")
                .excludePathPatterns(PUBLIC_AUTH)
                .order(2);

        registry.addInterceptor(strictAccountMatch()).addPathPatterns(STRICT_ACCOUNT).order(3);
        registry.addInterceptor(new AccountMatchInterceptor())
                .addPathPatterns("/api/**")
                .excludePathPatterns(PUBLIC_AUTH).excludePathPatterns("/api/auth/me").excludePathPatterns(STRICT_ACCOUNT)
                .order(3);

        registry.addInterceptor(settingsProof)
                .addPathPatterns("/api/settings", "/api/settings/**", "/api/labels", "/api/labels/**",
                        "/api/account", "/api/account/**",
                        "/api/auth/google/link", "/api/auth/google/link/confirm", "/api/auth/google/pair", "/api/auth/google/unpair")
                .order(4);

        registry.addInterceptor(new LoginActivityInterceptor(devices, clock))
                .addPathPatterns("/api/**")
                .excludePathPatterns(PUBLIC_AUTH).excludePathPatterns("/api/auth/logout")
                .order(5);
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/index.html")
                .addResourceLocations("classpath:/static/")
                .setUseLastModified(false).setCacheControl(CacheControl.noCache())
                .resourceChain(false).addTransformer((request, resource, chain) -> {
                    var page = chain.transform(request, resource);
                    String nonce = (String) request.getAttribute(SecurityHeadersFilter.STYLE_NONCE);
                    if (nonce == null) return page;
                    String html = page.getContentAsString(StandardCharsets.UTF_8)
                            .replace("<script type=\"module\"", "<script nonce=\"" + nonce + "\" type=\"module\"");
                    return new TransformedResource(page, html.getBytes(StandardCharsets.UTF_8));
                });

        registry.addResourceHandler("/assets/**")
                .addResourceLocations("classpath:/static/assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
    }

}
