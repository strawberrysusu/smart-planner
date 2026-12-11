// ====================================================================================
// 이 파일 한눈에 보기: WebConfig.java
// ====================================================================================
// [한마디로]
// 문지기(인터셉터) 세 명을 어느 주소 앞에, 어떤 순서로 세울지 정하는 파일이에요.
// 그리고 화면 파일을 브라우저가 얼마나 오래 저장해 두고 써도 되는지도 여기서 정해요.
// 식당으로 치면, 가게 입구에 확인 직원 세 명을 "누가 먼저 서고, 어떤 손님은 그냥
// 들여보낼지" 적어 둔 근무 배치표 같은 거예요. 실제 확인은 문지기 파일들이 하고,
// 이 파일은 배치만 해요.
//
// [왜 필요한가요]
// 문지기 클래스를 만들어 두기만 하면 스프링은 그것을 쓰지 않아요.
// 이 파일에서 "이 문지기를 이 주소 앞에 세워 주세요"라고 등록해야 비로소 일을 해요.
// 이 파일이 없으면 로그인하지 않은 사람도 /api 아래의 기능을 그대로 쓸 수 있게 돼요.
//
// [사이트에서 언제 실행되나요]
// - 이 파일의 메서드들은 서버(이 자바 프로그램)가 켜질 때 스프링이 한 번씩 불러요.
//   그때 배치표가 만들어져요.
// - 그 뒤로는 화면이 /api 로 시작하는 주소로 요청을 보낼 때마다, 여기서 세운 문지기들이
//   1번, 2번, 3번 순서로 먼저 살펴봐요. 로그인, 일정 추가, 팀 만들기 같은 요청이 모두
//   /api 로 시작해요.
//
// [앞뒤로 이어지는 파일]
// 스프링(서버를 켤 때) → 이 파일 → CsrfHeaderInterceptor (문지기 1)
//                                 → LoginCheckInterceptor (문지기 2)
//                                 → AccountMatchInterceptor (문지기 3)
// - 문지기 2에게 건네주는 것: UserRepository (회원 장부 담당), Clock (시계, TimeConfig 가
//   만들어 둠), 로그인 유지 시간 (application.properties 에 적힌 값)
// - 화면 쪽에서 문지기가 보는 표시(머리글)를 붙여 보내는 곳은 frontend/src/api.ts 예요.
//
// [새 기능을 만들 때 지킬 규칙]
// - 새 API 는 반드시 /api 아래에 만들어요. /api 밖에는 문지기가 없어요.
// - 로그인 없이 쓸 수 있는 주소는 가입(/api/auth/signup)과 로그인(/api/auth/login)
//   두 개뿐이에요. 함부로 늘리지 않아요.
// - GET 요청에서는 데이터를 바꾸지 않아요. GET 은 문지기 1의 헤더 검사를 받지 않고,
//   다른 사이트의 링크를 눌러 넘어와도 로그인 쿠키가 붙기 때문이에요.
//   GET 에서 데이터를 바꾸면 다른 사이트가 링크 하나로 몰래 바꾸게 만들 수 있어요.
//
// [이 파일에 나오는 낯선 말]
// - 서버: 요청을 받아서 답을 돌려주는 프로그램이에요. 우리 서버는 이 자바 프로그램이에요.
// - 브라우저: 크롬처럼 사이트 화면을 보여 주는 프로그램이에요. 서버에 요청을 보내는 쪽이에요.
// - 요청(request): 브라우저가 서버에 보내는 "이거 해 주세요"예요.
// - 주소(경로): /api/auth/login 처럼 "어디로 보내는 요청인지" 적은 글자예요.
// - API: 화면과 서버가 주고받기로 약속한 주소와 양식의 묶음이에요.
// - GET: 요청의 종류 중 하나예요. "보여 주세요"라는 뜻이에요.
// - 인터셉터: 요청이 컨트롤러에 닿기 전에 먼저 살펴보는 문지기예요.
// - 컨트롤러(Controller): 주문 받는 직원이에요. 요청을 받아 처리할 곳에 넘기고 답을 전해요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - 헤더(머리글): 요청이나 응답의 맨 위에 "이름: 값" 모양으로 붙는 덧붙임 정보예요.
// - 캐시(cache): 브라우저가 한 번 받은 파일을 저장해 두었다가 다시 쓰는 것이에요.
// - jar: 우리 프로그램을 파일 하나로 묶은 것이에요. 실제 서버에는 이 파일을 올려서 켜요.
// - 어노테이션: @ 로 시작하는 이름표예요. 클래스나 메서드에 붙이면 스프링이 그것을 보고
//   알아서 처리해 줘요.
// - 주입(생성자 주입): 필요한 객체를 우리가 new 로 만들지 않고, 스프링이 생성자에 넣어
//   주는 것이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/config 폴더에 있어요.
// config 폴더는 "프로그램 전체에 걸리는 설정과 문지기"를 모아 둔 곳이에요.
package com.planner.config;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock: "지금 몇 시인지" 알려 주는 시계예요. 자바 기본 도구예요.
// - Duration: "30분", "365일" 같은 시간의 길이를 담는 자바 기본 도구예요.
// - Value: 설정 파일(application.properties)에 적힌 값을 꺼내 달라는 이름표(@Value)예요.
// - Configuration: "이 클래스에는 설정이 들어 있다"는 이름표(@Configuration)예요.
// - CacheControl: "이 파일을 얼마나 오래 저장해 두고 써도 되는지"를 적는 도구예요.
// - InterceptorRegistry: 문지기를 적어 넣는 등록부예요.
// - ResourceHandlerRegistry: 화면 파일을 어떻게 내줄지 적어 넣는 등록부예요.
// - WebMvcConfigurer: 스프링이 "웹 설정을 바꾸고 싶으면 이 메서드들을 채우세요"라고
//   내놓은 약속 목록(인터페이스)이에요.
// - UserRepository: 회원 장부(users 표)에서 꺼내고 넣는 일을 맡는 우리 파일이에요.
import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.planner.user.UserRepository;

// 여기서부터 WebConfig 클래스예요. 문지기 세 명을 어느 주소 앞에, 어떤 순서로 세울지 정해요.
// (새 기능을 만들 때 지킬 규칙 세 가지는 이 파일 맨 위 [새 기능을 만들 때 지킬 규칙]에 있어요.)
//
// @Configuration: "이 클래스에는 설정이 들어 있다"는 이름표예요.
// 스프링은 서버를 켤 때 이 이름표가 붙은 클래스를 찾아서 객체를 하나 만들고,
// 그 안의 설정 메서드들을 불러요. 우리가 직접 new WebConfig(...) 를 쓰는 곳은 없어요.
//
// (문법) implements WebMvcConfigurer 는 "WebMvcConfigurer 라는 약속 목록을 따르겠다"는
// 뜻이에요. 이렇게 적어 두면 스프링이 아래 addInterceptors 와 addResourceHandlers 를
// 알아보고 불러 줘요.
@Configuration
public class WebConfig implements WebMvcConfigurer {

    // 회원 장부 담당(UserRepository)을 담아 두는 칸이에요.
    // 이 클래스가 직접 쓰지는 않고, 아래에서 문지기 2를 만들 때 건네줘요.
    // 문지기 2는 이것으로 "다른 곳에서 비밀번호가 바뀌었는지"를 장부(DB)에서 확인해요.
    // (문법) private 은 이 클래스 안에서만 쓸 수 있다는 표시예요.
    // (문법) final 은 한 번 정하면 바꿀 수 없다는 표시예요.
    private final UserRepository userRepository;
    // 시계를 담아 두는 칸이에요. 이것도 문지기 2에게 건네줘요.
    // 문지기 2는 이 시계로 "마지막으로 무언가를 한 뒤 얼마나 지났는지"를 계산해요.
    // 시계 객체는 같은 폴더의 TimeConfig 가 만들어서 스프링에 맡겨 둔 것이에요.
    private final Clock clock;
    // 로그인 유지 시간을 담는 칸이에요.
    // 값은 application.properties 의 server.servlet.session.timeout 에 적혀 있고, 30분이에요.
    // 문지기 2는 "사람이 마지막으로 무언가를 한 뒤" 이 시간이 지나면 세션을 끝내요.
    // 그러면 그 사람은 다시 로그인해야 해요.
    private final Duration idleLimit;

    // ------------------------------------------------------------------------------
    // 생성자: WebConfig 객체를 만들 때 한 번 실행돼요
    // ------------------------------------------------------------------------------
    // [누가 부르나요] 스프링이에요. 서버를 켤 때 스프링이 이 객체를 만들면서, 필요한 것
    //   세 가지를 알아서 넣어 줘요. 이것을 주입(생성자 주입)이라고 해요.
    // [받는 것]
    //   userRepository = 회원 장부 담당 (스프링이 보관하던 것)
    //   clock = 시계 (TimeConfig 가 만들어 둔 것)
    //   idleLimit = 로그인 유지 시간 (예: 30분)
    //
    // @Value("${server.servlet.session.timeout:30m}") 풀이:
    // - @Value 는 "설정 파일에 적힌 값을 꺼내서 이 자리에 넣어 달라"는 표시예요.
    // - ${ } 안의 server.servlet.session.timeout 은 꺼낼 설정의 이름이에요.
    // - 뒤의 :30m 은 "그 설정이 없으면 30분(30 minutes)으로 한다"는 뜻이에요.
    // - 스프링이 "30m" 이라는 글자를 30분짜리 Duration 으로 바꿔서 넣어 줘요.
    public WebConfig(UserRepository userRepository, Clock clock,
            @Value("${server.servlet.session.timeout:30m}") Duration idleLimit) {
        // 받은 세 가지를 위의 칸(필드)에 그대로 넣어 둬요. 아래 메서드에서 꺼내 쓰려고요.
        // (문법) this.userRepository 는 "이 객체의 칸", 오른쪽 userRepository 는 "방금 받은 값"
        // 이에요. 이름이 같아서 this. 로 구분해요.
        this.userRepository = userRepository;
        this.clock = clock;
        this.idleLimit = idleLimit;
    }

    // ------------------------------------------------------------------------------
    // addInterceptors: 문지기 세 명을 등록해요
    // ------------------------------------------------------------------------------
    // [하는 일] 문지기(인터셉터) 세 명을 등록부에 적어요. 문지기마다 "어느 주소 앞에 서는지",
    //   "어느 주소는 빼 주는지", "몇 번째로 서는지"를 정해요.
    // [언제 불리나요] 서버를 켤 때 스프링이 한 번 불러요. 요청이 올 때마다 불리는 것이
    //   아니에요. 요청이 올 때마다 도는 것은 여기서 등록해 둔 문지기들이에요.
    // [받는 것] registry = 문지기를 적어 넣는 등록부 (스프링이 건네줘요)
    // [돌려주는 것] 없어요. (문법) void 는 "돌려주는 값이 없다"는 표시예요.
    // [예로 따라가 보기]
    //   로그인하지 않은 사람이 일정 추가를 보냈다면 (/api 로 시작하는 주소로 가는 POST 요청)
    //   1) 문지기 1: 우리 화면이 붙이는 헤더가 있는지 봐요. 있으면 통과해요.
    //   2) 문지기 2: 세션에 회원 번호가 없어요. 그래서 401(로그인이 필요해요)과
    //      "로그인이 필요합니다." 문장을 돌려보내요.
    //   3) 요청은 여기서 끝나요. 문지기 3과 컨트롤러까지는 가지 못해요.
    //
    // (문법) @Override 는 "약속 목록(WebMvcConfigurer)에 있는 메서드를 내가 채워 쓴다"는
    // 표시예요. 이름을 잘못 적으면 자바가 알려 줘요.
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 1번 문지기(CsrfHeaderInterceptor)를 세워요.
        // - 하는 일: 무언가를 바꾸는 요청(POST 등)에 우리 화면이 붙이는 헤더
        //   (X-Requested-With)가 있는지 봐요. 없으면 403(허용되지 않는 요청)으로 돌려보내요.
        //   다른 사이트가 로그인한 사람 몰래 우리 서버로 요청을 보내는 것을 막으려는 거예요.
        // - addInterceptor(new ...): 문지기 객체를 새로 만들어서 등록부에 적어요.
        // - addPathPatterns("/api/**"): /api 로 시작하는 모든 주소 앞에 세워요.
        //   ** 는 "그 아래 무엇이 오든 전부"라는 뜻이에요.
        // - order(1): 첫 번째로 서요. 숫자가 작을수록 먼저 살펴봐요.
        // (문법) 줄 앞의 점(.)은 앞줄의 결과에 이어서 다음 일을 시키는 거예요.
        // 한 문장을 읽기 좋게 세 줄로 나눠 쓴 것이에요.
        registry.addInterceptor(new CsrfHeaderInterceptor())
                .addPathPatterns("/api/**")
                .order(1);

        // 2번 문지기(LoginCheckInterceptor)를 세워요.
        // - 하는 일: 로그인했는지 봐요. 아니면 401(로그인이 필요해요)로 돌려보내요.
        //   로그인했더라도 30분 동안 아무것도 안 했거나, 다른 곳에서 비밀번호가 바뀌었으면
        //   세션을 끝내요.
        // - new LoginCheckInterceptor(userRepository, clock, idleLimit): 문지기 2가 일할 때
        //   필요한 회원 장부 담당, 시계, 로그인 유지 시간을 건네주면서 만들어요.
        // - addPathPatterns("/api/**"): /api 로 시작하는 모든 주소 앞에 세워요.
        // - excludePathPatterns(...): 가입과 로그인 두 주소만 빼 줘요.
        //   가입하거나 로그인하려는 사람은 아직 로그인한 상태일 수가 없기 때문이에요.
        // - order(2): 두 번째로 서요.
        registry.addInterceptor(new LoginCheckInterceptor(userRepository, clock, idleLimit))
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/signup", "/api/auth/login")
                .order(2);

        // 3번 문지기(AccountMatchInterceptor)를 세워요.
        // - 하는 일: 화면이 믿는 회원 번호(X-Planner-User 라는 헤더에 적어 보내요)가
        //   세션의 회원 번호와 같은지 봐요. 다른 탭에서 계정이 바뀐 경우를 잡으려는 거예요.
        //   다르면 409(이미 있는 것과 부딪혀요)로 돌려보내요.
        // - 빼 주는 주소는 가입, 로그인, 그리고 "지금 누구인지" 묻는 /api/auth/me 예요.
        //   /api/auth/me 는 번호가 엇갈렸을 때 화면이 다시 맞추려고 부르는 주소라서,
        //   여기까지 막으면 화면이 다시 맞출 길이 없어져요.
        // - order(3): 세 번째로 서요. 문지기 2가 로그인을 먼저 확인한 뒤에 봐요.
        registry.addInterceptor(new AccountMatchInterceptor())
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/signup", "/api/auth/login", "/api/auth/me")
                .order(3);
    }

    // ------------------------------------------------------------------------------
    // addResourceHandlers: 화면 파일을 브라우저가 얼마나 오래 저장해도 되는지 정해요
    // ------------------------------------------------------------------------------
    // [하는 일] /assets/ 아래의 화면 파일은 브라우저가 1년 동안 저장해 두고 써도 된다고
    //   알려 주게 해요. 화면 파일은 배포용 jar 에만 들어 있어요. (build.gradle 참고)
    // [언제 불리나요] 서버를 켤 때 스프링이 한 번 불러요. 그 뒤로 브라우저가 /assets/ 아래
    //   파일을 달라고 할 때마다 여기서 정한 대로 답이 나가요.
    // [받는 것] registry = 화면 파일을 어떻게 내줄지 적어 넣는 등록부 (스프링이 건네줘요)
    // [돌려주는 것] 없어요.
    //
    // 화면 파일의 종류마다 저장 규칙이 달라요.
    // - /assets/ 아래 파일(index-BlUIwBVI.js 같은 것): 이름에 내용의 지문이 붙어 있어요.
    //   내용이 바뀌면 이름도 바뀌어요. 같은 이름이면 내용도 같다는 뜻이라서,
    //   1년 동안 서버에 다시 묻지 않고 써도 돼요. 이 메서드가 정하는 것이 이 부분이에요.
    // - index.html 과 나머지: application.properties 의 no-cache 설정으로, 쓸 때마다
    //   서버에 "바뀌었나요?"를 물어요. 또 파일 시각(Last-Modified)으로는 답하지 않게
    //   해서(use-last-modified=false) 브라우저가 매번 새로 받아요.
    //   이렇게 하는 까닭: 새 버전을 올리거나 예전 버전으로 되돌린 뒤, 브라우저가 다른
    //   버전의 index.html 을 붙잡고 있다가 없어진 파일을 찾는 일을 막으려는 거예요.
    // - API 의 답: SecurityHeadersFilter 가 Cache-Control: no-store 를 붙여요.
    //   브라우저가 저장하지 않는다는 뜻이에요.
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 이 세 줄이 한 문장이에요.
        // - addResourceHandler("/assets/**"): 주소가 /assets/ 로 시작하는 요청에 적용해요.
        // - addResourceLocations("classpath:/static/assets/"): 그 파일들은 프로그램 안의
        //   static/assets 폴더에서 찾아요. classpath: 는 "프로그램 안에 함께 묶인 파일"을
        //   가리키는 말이에요.
        // - setCacheControl(...): 응답에 저장 규칙을 붙여요.
        //   maxAge(Duration.ofDays(365)) = 365일 동안 다시 묻지 않고 써도 돼요.
        //   cachePublic() = 중간에서 전달해 주는 장치가 저장해 두어도 돼요.
        //   immutable() = 이 파일은 내용이 바뀌지 않으니 새로고침해도 다시 묻지 않아도 돼요.
        registry.addResourceHandler("/assets/**")
                .addResourceLocations("classpath:/static/assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
    }

}
