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

@SpringBootTest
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

    @Autowired SpoonEntryRepository entries;

    @Test
    void legacyBalanceCarriesOnceAndRestDaysEarnOnlyStageDew() {
        at("2026-12-09T10:00");
        Long userId = users.save(new User("start-" + UUID.randomUUID() + "@example.com", "x", "시작")).getId();
        assertThat(spoons.status(userId).balance()).isZero();
        entries.save(new SpoonEntry(userId, "EARN", 50, 50, "schedule:1", LocalDateTime.ofInstant(now, TimeConfig.ZONE)));
        assertThat(spoons.begin(userId).balance()).isEqualTo(50);
        spoons.spend(userId, 30, "buy:1");
        assertThat(spoons.recordActivity(userId, 4, "schedule:1")).isZero();
        assertThat(spoons.begin(userId).growth().activity()).isZero();
        at("2027-01-04T10:00");
        assertThat(spoons.status(userId).growth().sprouts()).isEqualTo(26 * 40);
        assertThat(spoons.status(userId).balance()).isEqualTo(20 + 50);
    }
}
