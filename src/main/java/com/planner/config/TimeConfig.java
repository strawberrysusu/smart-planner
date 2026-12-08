package com.planner.config;

import java.time.Clock;
import java.time.ZoneId;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// 시간에 관한 설정 두 가지.
// 1. 이 앱의 "지금"은 언제나 한국 시간으로 잰다. 서버 컴퓨터가 다른 나라 시간으로 맞춰져 있어도 같다
// 2. @Scheduled 가 붙은 메서드를 정해진 때마다 실행하게 켠다 (알림 작업이 1분마다 돈다)
@Configuration
@EnableScheduling
public class TimeConfig {

    private static final Logger log = LoggerFactory.getLogger(TimeConfig.class);

    // 일정의 날짜와 시각은 전부 한국 시간으로 적고 읽는다
    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    // 지금 시각을 알려 주는 시계. 알림 작업은 LocalDateTime.now() 대신 이 시계로 지금을 잰다.
    // 테스트에서는 이 시계 대신 정해 둔 시각을 직접 넘겨서 확인한다
    @Bean
    public Clock clock() {
        // 서버를 켤 때 로그에 한 줄 남긴다. 운영 서버에서 "Asia/Seoul" 이 찍히는지 보면 시간대 설정을 확인할 수 있다
        // (main 에서 정하는 프로그램 기본 시간대. SmartPlannerApplication 참고)
        log.info("JVM 기본 시간대: {}", ZoneId.systemDefault());
        return Clock.system(ZONE);
    }

}
