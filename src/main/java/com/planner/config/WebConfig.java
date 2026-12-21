// ====================================================================================
// 이 파일 한눈에 보기: WebConfig.java
// ====================================================================================
// [한마디로]
// 문지기(인터셉터)들을 어느 주소 앞에, 어떤 순서로 세울지 정하는 파일이에요.
// 식당으로 치면, 가게 입구에 확인 직원들을 "누가 먼저 서고, 어떤 손님은 그냥 들여보낼지"
// 적어 둔 근무 배치표 같은 거예요. 실제 확인은 문지기 파일들이 하고, 이 파일은 배치만 해요.
// 그리고 화면 파일을 브라우저가 얼마나 오래 저장해 두고 써도 되는지도 여기서 정해요.
//
// [왜 필요한가요]
// 문지기 클래스를 만들어 두기만 하면 스프링은 그것을 쓰지 않아요.
// 여기서 "이 문지기를 이 주소 앞에 세워 주세요"라고 등록해야 비로소 일을 해요.
// 이 파일이 없으면 로그인하지 않은 사람도 /api 아래의 기능을 그대로 쓸 수 있게 돼요.
//
// [사이트에서 언제 실행되나요]
// - addInterceptors 와 addResourceHandlers 는 서버가 켜질 때 스프링이 한 번씩 불러요.
// - 그 뒤로는 화면이 /api 로 시작하는 주소로 요청을 보낼 때마다 문지기 1번부터 4번까지
//   차례로 살펴봐요. 로그인, 일정 추가, 팀 만들기 같은 요청이 모두 /api 로 시작해요.
// - googleLinkGuard 는 설정 화면에서 Google 계정을 연결하려고 할 때 쓰여요
//   (GoogleAuthController 의 nonce 메서드가 불러요).
//
// [앞뒤로 이어지는 파일]
// 스프링(서버를 켤 때) → 이 파일 → CsrfHeaderInterceptor (문지기 1)
//                                 → LoginCheckInterceptor (문지기 2)
//                                 → AccountMatchInterceptor (문지기 3)
//                                 → LoginActivityInterceptor (문지기 4)
// 로그인 유지 장치(PersistentLoginService)와 시계(TimeConfig 가 만든 Clock)를 문지기 2, 4 에게
// 건네줘요. 화면에서 문지기가 보는 표시(머리글)를 붙여 보내는 곳은 frontend/src/api.ts 예요.
//
// [이 파일에 나오는 낯선 말]
// - 인터셉터: 요청이 컨트롤러에 닿기 전에 먼저 살펴보는 문지기예요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - 머리글(헤더): 요청이나 응답 맨 위에 붙는 "추가 정보 줄"이에요. 이름과 값으로 되어 있어요.
// - 어노테이션: @ 로 시작하는 이름표예요. 스프링이 그것을 보고 알아서 처리해 줘요.
// - 빈(bean): 스프링이 켜질 때 미리 만들어서 보관해 두는 객체예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.config 폴더(패키지)에 있어요. 서버 전체에 걸린 설정을 모아 둔 곳이에요.
package com.planner.config;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock: 지금 시각을 알려 주는 시계 (TimeConfig 가 만들어 둠)
// - Duration: "30분" 같은 시간의 길이를 담는 자바 기본 도구
// - Value, Bean, Configuration: 스프링의 이름표들 (아래 해당 자리에서 풀어요)
// - CacheControl: 브라우저에게 "이 파일을 얼마나 저장해 둬도 되는지" 알리는 도구
// - UserRepository: 회원 장부(DB)에서 회원 정보를 꺼내 오는 담당
// - PersistentLoginService: "이 기기에서 로그인 유지"를 맡는 곳
// - GoogleLinkGuard: Google 연결 요청에 문지기들을 직접 거치게 하는 도구
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;

// 스프링이 만든 도구들이에요. 설정 값 읽기, 보관할 객체 등록, 문지기와 화면 파일 규칙 등록에 써요.
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
// 아래 세 줄은 문지기 명부, 화면 파일 규칙 명부, 그리고 "웹 설정을 고치겠다"는 약속(WebMvcConfigurer)이에요.
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.TransformedResource;

// 우리 프로젝트의 다른 폴더에 있는 클래스들이에요.
import com.planner.user.UserRepository;
import com.planner.auth.PersistentLoginService;
import com.planner.auth.SettingsProof;
import com.planner.auth.GoogleLinkGuard;

// 요청과 응답을 나타내는 도구예요. strictAccountMatch 가 요청의 머리글을 읽을 때 써요.
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 새 API는 /api 아래에 만든다(밖에는 로그인 검사가 없다). GET은 헤더 검사가 없고 외부 링크에도 쿠키가 붙으므로 자료를 바꾸지 않는다.
// Google 계정 연결용 nonce는 로그인 예외 경로지만 본문 확인 뒤 보호 경로와 같은 검사를 거친다.
// 문지기들을 어느 주소 앞에, 어떤 순서로 세울지 정한다.
//
// 규칙
// - 새 API 는 반드시 /api 아래에 만든다. /api 밖에는 문지기가 없다
// - 로그인 예외는 공개 설정, 가입, 로그인, nonce, 별도 서버 인증을 하는 단어 학습 코드 교환과 시연용 API다.
//   Google 계정 연결용 nonce는 본문을 확인한 뒤 보호 경로와 같은 검사를 거친다.
// - GET 요청에서는 데이터를 바꾸지 않는다. GET 은 헤더 검사를 하지 않고, 다른 사이트의 링크로 넘어와도 로그인 쿠키가 붙기 때문이다
//
// @Configuration: "이 클래스에는 설정이 들어 있다"는 이름표예요.
// 스프링이 서버를 켤 때 이 클래스를 읽고, 안의 @Bean 메서드와 아래 두 설정 메서드를 불러요.
// implements WebMvcConfigurer 는 "스프링 웹의 설정을 이 클래스에서 고치겠다"는 약속이에요.
// 이것을 적어 두어야 스프링이 addInterceptors 와 addResourceHandlers 를 불러 줘요.
@Configuration
public class WebConfig implements WebMvcConfigurer {

    // 회원 장부 담당. 문지기 2가 "이 회원의 비밀번호가 바뀌었나"를 확인할 때 써요.
    private final UserRepository userRepository;
    // 지금 시각을 알려 주는 시계. 문지기 2, 4 가 "마지막으로 쓴 지 얼마나 됐나"를 잴 때 써요.
    private final Clock clock;
    // "이 기기에서 로그인 유지"를 맡는 곳. 문지기 2, 4 가 기기 번호표가 유효한지 볼 때 써요.
    private final PersistentLoginService devices;
    // 로그인 유지 시간 (application.properties 의 server.servlet.session.timeout = 30분).
    // 문지기 2는 "사람이 마지막으로 무언가를 한 뒤" 이 시간이 지나면 세션을 끝낸다
    private final Duration idleLimit;
    private final SettingsProof settingsProof;

    // 생성자예요. 스프링이 이 클래스의 객체를 만들 때 필요한 것들을 넣어 줘요(주입).
    // @Value("${server.servlet.session.timeout:30m}") 는 설정 파일(application.properties)의
    // server.servlet.session.timeout 값을 읽어서 idleLimit 에 넣어 달라는 표시예요.
    // 콜론 뒤의 30m 은 설정 파일에 그 값이 없을 때 쓰는 기본값(30분)이에요.
    public WebConfig(UserRepository userRepository, Clock clock,
            @Value("${server.servlet.session.timeout:30m}") Duration idleLimit, PersistentLoginService devices, SettingsProof settingsProof) {
        this.settingsProof = settingsProof;
        // 받은 것들을 위에서 만든 칸에 하나씩 넣어 둬요. 이 클래스 안의 다른 메서드가 나중에 꺼내 써요.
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

    private static final String[] STRICT_ACCOUNT = { "/api/settings/auto-logout", "/api/reauth", "/api/reauth/email", "/api/auth/google/link", "/api/auth/google/link/confirm",
            "/api/auth/local-key", "/api/auth/voca/authorize",
            "/api/calendar/account-summary", "/api/auth/google/pair", "/api/auth/google/unpair",
            "/api/account", "/api/account/**" };

    // 문지기 3(AccountMatchInterceptor)의 "엄격한 판"을 만들어 돌려줘요.
    // 위 주소는 화면이 "나는 몇 번 회원이에요"라는 머리글(X-Planner-User)을
    // 반드시 달고 있어야 하고, 그 번호가 지금 로그인한 회원과 같아야 해요.
    // 보통 문지기 3 은 머리글이 없으면 그냥 통과시키지만(자동 테스트나 curl 을 위해서),
    // 이 엄격한 판은 사이트 화면이 아닌 곳에서 보낸 요청이라도 머리글이 없으면 막아요.
    //
    // (문법) new AccountMatchInterceptor() { ... } 는 원래 문지기를 이어받아 일부만 바꾼
    // 이름 없는 새 문지기를 바로 만드는 모양이에요. 바꾸는 부분은 preHandle 하나예요.
    // @Override 는 "원래 문지기의 메서드를 내 방식으로 다시 쓴다"는 표시예요.
    private static AccountMatchInterceptor strictAccountMatch() {
        return new AccountMatchInterceptor() {
            @Override public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
                    throws Exception {
                // 머리글이 아예 없으면 409(다른 탭에서 계정이 바뀌었다는 응답 번호)로 돌려보내고 끝내요.
                // 원래 문지기는 이 경우 통과시키지만, 엄격한 판은 막는다는 점이 다른 곳이에요.
                if (request.getHeader(HEADER) == null) return accountChanged(response);
                // 머리글이 있으면 원래 문지기가 하던 대로 번호가 같은지 확인해요.
                return super.preHandle(request, response, handler);
            }
        };
    }

    // ------------------------------------------------------------------------------
    // googleLinkGuard: Google 계정 연결 요청을 문지기들에게 직접 거치게 하는 도구
    // ------------------------------------------------------------------------------
    // [하는 일] 문지기 2, 3(엄격한 판), 4 를 차례로 직접 불러서 모두 통과해야 true 를 돌려줘요.
    // [언제 불리나요] GoogleAuthController 의 nonce 메서드가, 요청의 용도가 "link"(연결)일 때 불러요.
    //   서버가 켜질 때 스프링이 이 메서드를 불러 결과를 보관해 둬요.
    // [왜 필요한가요] /api/auth/google/nonce 는 로그인하기 전에도 불러야 해서 위 PUBLIC_AUTH 에
    //   들어 있어요. 그래서 문지기 2~4 가 자동으로 서지 않아요. 그런데 요청 본문을 읽어 보니 용도가
    //   "연결"이면 로그인한 사람만 할 수 있는 일이라, 다른 보호된 주소와 똑같은 검사를 직접 거치게 해요.
    //
    // @Bean: "이 메서드가 돌려주는 객체를 스프링이 보관해 달라"는 이름표예요.
    // 다른 클래스(GoogleAuthController)가 생성자에 GoogleLinkGuard 를 적어 두면 스프링이 이것을 넣어 줘요.
    @Bean
    GoogleLinkGuard googleLinkGuard() {
        // 문지기 2 (로그인 확인), 3 (엄격한 계정 일치), 4 (마지막으로 쓴 시각 갱신)를 만들어 둬요.
        var login = new LoginCheckInterceptor(userRepository, devices, clock, idleLimit);
        var account = strictAccountMatch();
        var activity = new LoginActivityInterceptor(devices, clock);
        // (문법) (request, response) -> ... 는 람다예요. 이름 없이 짧게 쓴 메서드로, 요청과 응답을 받아
        // true 나 false 를 돌려줘요. && 는 "그리고"예요. 왼쪽이 false 면 오른쪽은 실행하지 않아요.
        // 그래서 로그인 확인에서 막히면 뒤의 두 문지기는 부르지 않고, 막은 문지기가 이미 응답에
        // 적어 둔 오류를 그대로 쓰게 돼요. 세 번째 자리의 null 은 handler(어느 메서드로 갈 요청인지)인데,
        // 이 문지기들은 그 값을 쓰지 않아서 비워 둬요.
        return (request, response) -> login.preHandle(request, response, null)
                && account.preHandle(request, response, null) && activity.preHandle(request, response, null);
    }

    // ------------------------------------------------------------------------------
    // addInterceptors: 문지기 배치표 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 문지기 네 명을 어느 주소 앞에, 어떤 번호 순서로 세울지 스프링에 알려 줘요.
    // [언제 불리나요] 서버가 켜질 때 스프링이 한 번 불러요. 우리가 직접 부르지 않아요.
    // [받는 것] registry = 문지기를 등록하는 명부. 스프링이 넘겨 줘요.
    // [돌려주는 것] 없어요(void). 명부에 적어 넣는 것이 일이에요.
    //
    // 아래의 .order(번호) 는 서는 순서예요. 번호가 작은 문지기가 먼저 살펴보고, 한 명이라도 막으면
    // 요청은 컨트롤러까지 가지 못하고 그 자리에서 오류 응답으로 돌아가요.
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 1번: /api 로 시작하는 모든 요청. 바꾸는 요청에 헤더가 있는지 본다
        // (문법) "/api/**" 는 /api 로 시작하는 모든 주소를 뜻해요. ** 는 "뒤에 뭐가 와도"예요.
        // addPathPatterns 는 "이 주소들 앞에 세운다"는 뜻이에요.
        registry.addInterceptor(new CsrfHeaderInterceptor())
                .addPathPatterns("/api/**")
                .order(1);

        // 2번은 /api 요청에서 로그인 상태를 확인해요. 가입·이메일 로그인·Google 설정 조회·일회용 값 발급·
        // Google 로그인은 위의 PUBLIC_AUTH 목록에 있어서 이 검사를 건너뛰어요.
        // 30분 동안 활동이 없으면 세션은 만료돼요. 유효한 로그인 유지 쪽지가 있으면 다시 본인을 확인할 수 있어요.
        // 다른 곳에서 비밀번호를 바꿨다면 변경 전의 로그인 정보로 계속 사용할 수 없어요.
        // excludePathPatterns 는 "이 주소들은 이 문지기가 보지 않는다"는 뜻이에요.
        registry.addInterceptor(new LoginCheckInterceptor(userRepository, devices, clock, idleLimit))
                .addPathPatterns("/api/**")
                .excludePathPatterns(PUBLIC_AUTH)
                .order(2);

        // 3번: 화면이 믿는 회원 번호(X-Planner-User)가 세션의 회원 번호와 같은지 본다 (다른 탭에서 계정이 바뀐 경우).
        // "지금 누구인지" 묻는 /api/auth/me 는 빼 준다. 엇갈렸을 때 화면이 다시 맞추려고 부르는 주소이기 때문이다
        // 계정 연결·기기 저장용 키 요청은 엄격한 판을 거쳐요. 보통 판에서는 중복 검사를 피하려고 빼요.
        registry.addInterceptor(strictAccountMatch()).addPathPatterns(STRICT_ACCOUNT).order(3);
        registry.addInterceptor(new AccountMatchInterceptor())
                .addPathPatterns("/api/**")
                .excludePathPatterns(PUBLIC_AUTH).excludePathPatterns("/api/auth/me").excludePathPatterns(STRICT_ACCOUNT)
                .order(3);

        // 4번은 사람이 직접 보낸 요청에서 마지막 활동 시각을 기록하고 갱신 조건에 맞으면 기기 쪽지의 기한도 늘려요.
        // 번호는 적용되는 검사끼리의 순서예요. 예를 들어 /api/auth/me는 3번을 건너뛰고 1 → 2 → 4로 가요.
        // 로그아웃(/api/auth/logout)은 빼 줘요. 로그아웃은 로그인 기록을 지우는 요청이라서,
        // 기한을 늘리거나 세션을 새로 만들 이유가 없기 때문이에요.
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

    // ------------------------------------------------------------------------------
    // addResourceHandlers: 화면 파일을 브라우저가 저장해 두는 기간
    // ------------------------------------------------------------------------------
    // [하는 일] /assets/ 아래 파일은 1년 동안 서버에 다시 묻지 않고 브라우저가 저장해 둔 것을 써도 된다고 알려 줘요.
    // [언제 불리나요] 서버가 켜질 때 스프링이 한 번 불러요.
    // [받는 것] registry = 화면 파일 규칙을 적는 명부. 스프링이 넘겨 줘요.
    //
    // 화면 파일을 브라우저가 얼마나 오래 저장해 두고 써도 되는지 (배포용 jar 에만 화면 파일이 들어 있다. build.gradle 참고)
    // - /assets/ 아래 파일(index-BlUIwBVI.js 같은 것)은 이름에 내용의 지문이 붙어서, 내용이 바뀌면 이름도 바뀐다.
    //   그래서 1년 동안 서버에 다시 묻지 않고 써도 된다
    // - index.html 과 나머지는 application.properties 의 no-cache 설정으로 쓸 때마다 서버에 "바뀌었나요?" 를 묻는다.
    //   파일 시각(Last-Modified)으로는 답하지 않게 해서(use-last-modified=false) 브라우저가 매번 새로 받는다.
    //   새 버전을 올리거나 예전 버전으로 되돌린 뒤 브라우저가 다른 버전의 index.html 을 붙잡고 있다가 없어진 파일을 찾는 일을 막는다
    // - API 의 답은 SecurityHeadersFilter 가 Cache-Control: no-store 를 붙인다 (브라우저가 저장하지 않음)
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 요청마다 다른 GIS 스타일 nonce를 쓰므로 변환된 HTML을 재사용하지 않는다.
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

        // 주소가 /assets/ 로 시작하는 요청은 jar 안의 static/assets/ 폴더에서 파일을 꺼내 답해요.
        // classpath: 는 "프로그램 꾸러미(jar) 안에서 찾으라"는 뜻이에요.
        // 마지막 줄은 저장 기간 규칙이에요. maxAge 365일, cachePublic 은 누구나 저장해 둬도 된다는 뜻,
        // immutable 은 "이 파일은 절대 안 바뀌니 확인하러 오지 말라"는 뜻이에요.
        registry.addResourceHandler("/assets/**")
                .addResourceLocations("classpath:/static/assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
    }

}
