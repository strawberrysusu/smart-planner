package com.planner.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;

import com.planner.config.TimeConfig;
import com.planner.support.Together;

class AttemptLimiterTests {

    private static final class MovingClock extends Clock {
        private Instant now = Instant.parse("2026-12-09T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return TimeConfig.ZONE;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private final MovingClock clock = new MovingClock();
    private final AttemptLimiter limiter = new AttemptLimiter(clock, 5, Duration.ofMinutes(15));

    @Test
    void blocksAfterTheLimitUntilTheWindowEnds() {
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.checkAndCount("7")).isNull();
            clock.advance(Duration.ofMinutes(1));
        }
        assertThat(limiter.checkAndCount("7")).isEqualTo(Duration.ofMinutes(10));
        assertThat(limiter.waitTime("7")).isEqualTo(Duration.ofMinutes(10));
        assertThat(limiter.checkAndCount("8")).isNull();
        clock.advance(Duration.ofMinutes(10));
        assertThat(limiter.checkAndCount("7")).isNull();
        assertThat(limiter.waitTime("7")).isNull();
    }

    @Test
    void forgetAndUndo() {
        for (int i = 0; i < 4; i++) {
            limiter.checkAndCount("a");
        }
        limiter.forget("a");
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.checkAndCount("a")).isNull();
        }
        assertThat(limiter.checkAndCount("a")).isNotNull();

        for (int i = 0; i < 5; i++) {
            limiter.checkAndCount("b");
        }
        limiter.undo("b");
        assertThat(limiter.checkAndCount("b")).isNull();
        assertThat(limiter.checkAndCount("b")).isNotNull();
    }

    @Test
    void manyAtTheSameMomentStillStopAtTheLimit() throws Exception {
        List<Callable<Object>> jobs = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            jobs.add(() -> limiter.checkAndCount("same") == null ? "counted" : "blocked");
        }
        List<Object> results = Together.run(jobs);
        assertThat(results.stream().filter("counted"::equals).count()).isEqualTo(5);
        assertThat(results.stream().filter("blocked"::equals).count()).isEqualTo(45);
    }

}
