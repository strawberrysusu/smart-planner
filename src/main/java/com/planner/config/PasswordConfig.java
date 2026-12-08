package com.planner.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

// 비밀번호를 바꿔 주는 도구를 스프링에 등록한다
@Configuration
public class PasswordConfig {

    // BCrypt: 비밀번호를 되돌릴 수 없는 글자로 바꾸는 방식. 같은 비밀번호라도 매번 다른 결과가 나온다
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

}
