package com.planner;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.planner.config.TimeConfig;

@SpringBootApplication
public class SmartPlannerApplication {

    public static void main(String[] args) {
        // 이 프로그램의 기본 시간대를 한국 시간으로 정한다.
        // 서버 컴퓨터가 다른 나라 시간(예: 운영 서버는 UTC)으로 맞춰져 있어도 가입 시각, 일정 시각이 한국 시간으로 저장된다.
        // 스프링과 DB 연결이 만들어지기 전에 해야 하므로 맨 앞에 둔다
        TimeZone.setDefault(TimeZone.getTimeZone(TimeConfig.ZONE));
        SpringApplication.run(SmartPlannerApplication.class, args);
    }

}
