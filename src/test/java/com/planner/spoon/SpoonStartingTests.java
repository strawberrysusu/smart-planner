package com.planner.spoon;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.InstantSource;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.planner.config.TimeConfig;
import com.planner.user.User;
import com.planner.user.UserRepository;

// 정한 달에만 모든 사용자가 기본 스푼 50개를 가지고 시작하는지 확인한다
@SpringBootTest(properties = { "planner.spoons.starting=50", "planner.spoons.starting-month=2026-12" })
@AutoConfigureTestDatabase
class SpoonStartingTests {

    private static volatile Instant now;

    @TestConfiguration
    static class TestClock {
        @Bean
        @Primary
        Clock spoonClock() {
            return ((InstantSource) () -> now).withZone(TimeConfig.ZONE);
        }
    }

    @Autowired
    private SpoonService spoons;
    @Autowired
    private UserRepository users;

    private static void at(String koreaTime) {
        now = LocalDateTime.parse(koreaTime).atZone(TimeConfig.ZONE).toInstant();
    }

    @Test
    void onlyTheChosenMonthStartsWithFiftySpoonsThatDoNotCountTowardTheLimits() {
        at("2026-12-09T10:00");
        Long userId = users.save(new User("start-" + UUID.randomUUID() + "@example.com", "x", "시작")).getId();

        assertThat(spoons.status(userId)).isEqualTo(new SpoonService.Status(50, 0, 50, 0, 200));
        spoons.spend(userId, 30, "buy:1");
        spoons.earn(userId, 4, "schedule:1");
        assertThat(spoons.status(userId)).isEqualTo(new SpoonService.Status(24, 4, 50, 4, 200));

        // 다음 달에는 남은 스푼이 사라지고, 기본 스푼도 주지 않는다
        at("2027-01-04T10:00");
        assertThat(spoons.status(userId).balance()).isZero();
    }

}
