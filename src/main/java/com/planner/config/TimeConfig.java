package com.planner.config;

import java.time.Clock;
import java.time.ZoneId;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class TimeConfig {

    private static final Logger log = LoggerFactory.getLogger(TimeConfig.class);

    public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    @Bean
    public Clock clock() {
        log.info("JVM 기본 시간대: {}", ZoneId.systemDefault());
        return Clock.system(ZONE);
    }

}
