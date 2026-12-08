package com.planner.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// 문지기 두 명을 어느 주소 앞에, 어떤 순서로 세울지 정한다.
//
// 규칙
// - 새 API 는 반드시 /api 아래에 만든다. /api 밖에는 문지기가 없다
// - 로그인 없이 쓸 수 있는 주소는 아래 두 개뿐이다. 함부로 늘리지 않는다
// - GET 요청에서는 데이터를 바꾸지 않는다. GET 은 헤더 검사를 하지 않고, 다른 사이트의 링크로 넘어와도 로그인 쿠키가 붙기 때문이다
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 1번: /api 로 시작하는 모든 요청. 바꾸는 요청에 헤더가 있는지 본다
        registry.addInterceptor(new CsrfHeaderInterceptor())
                .addPathPatterns("/api/**")
                .order(1);

        // 2번: /api 로 시작하는 모든 요청. 로그인했는지 본다. 가입과 로그인만 빼 준다
        registry.addInterceptor(new LoginCheckInterceptor())
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/signup", "/api/auth/login")
                .order(2);
    }

}
