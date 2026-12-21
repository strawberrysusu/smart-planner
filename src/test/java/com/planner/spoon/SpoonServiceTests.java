package com.planner.spoon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.InstantSource;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.common.RuleException;
import com.planner.config.TimeConfig;
import com.planner.support.Together;
import com.planner.user.User;
import com.planner.user.UserRepository;

@SpringBootTest
@AutoConfigureTestDatabase
class SpoonServiceTests {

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

    @Autowired
    private ScheduleRepository schedules;

    private Long userId;

    @BeforeEach
    void newUser() {
        at("2026-12-09T10:00");
        userId = users.save(new User("spoon-" + UUID.randomUUID() + "@example.com", "x", "스푼")).getId();
    }

    private static void at(String koreaTime) {
        now = LocalDateTime.parse(koreaTime).atZone(TimeConfig.ZONE).toInstant();
    }

    @Test
    void unfinishedPlansChangeOnlyTheWeeklyAppearance() {
        var today = LocalDateTime.parse("2026-12-09T10:00").toLocalDate();
        var start = java.time.LocalTime.of(9, 0);
        spoons.earn(userId, 25, "reward");
        spoons.spend(userId, 5, "purchase");
        var before = spoons.status(userId);
        var event = schedules.save(new Schedule(userId, today, start, start.plusHours(2), "plan", null, true));
        assertThat(spoons.status(userId)).isEqualTo(before);
        at("2026-12-09T11:00");
        assertThat(spoons.status(userId).hasWeeklySetback()).isTrue();
        event.changeCompleted(today.atTime(11, 0));
        schedules.save(event);
        assertThat(spoons.status(userId)).isEqualTo(before);

        var cancelled = new Schedule(userId, today.plusDays(1), start, null, "cancelled", null, true);
        cancelled.moveToTrash(today.atTime(11, 0));
        schedules.save(cancelled);
        var after = spoons.status(userId);
        assertThat(after.hasWeeklySetback()).isTrue();
        assertThat(after.balance()).isEqualTo(20);
        assertThat(after.earnedThisWeek()).isEqualTo(25);
        at("2026-12-14T00:00");
        assertThat(spoons.status(userId).hasWeeklySetback()).isFalse();
    }

    @Test
    void sameSourceIsPaidOnlyOnce() {
        SpoonEntry first = spoons.earn(userId, 4, "schedule:1");
        SpoonEntry again = spoons.earn(userId, 8, "schedule:1");

        assertThat(again.getId()).isEqualTo(first.getId());
        assertThat(spoons.status(userId).balance()).isEqualTo(4);
    }

    @Test
    void weeklyLimitPaysTheRestThenZeroAndReopensOnMonday() {
        spoons.earn(userId, 47, "a");

        SpoonEntry partial = spoons.earn(userId, 8, "b");
        assertThat(partial.getAmount()).isEqualTo(3);
        assertThat(partial.getRequestedAmount()).isEqualTo(8);
        assertThat(spoons.earn(userId, 8, "c").getAmount()).isZero();

        at("2026-12-13T23:59");
        assertThat(spoons.earn(userId, 8, "d").getAmount()).isZero();
        at("2026-12-14T00:00");
        assertThat(spoons.earn(userId, 8, "e").getAmount()).isEqualTo(8);
        // 한도 때문에 못 받은 일정은 다음 주에 다시 완료해도 새로 받지 않는다
        assertThat(spoons.earn(userId, 8, "c").getAmount()).isZero();
    }

    @Test
    void monthlyLimitStopsAtTwoHundredEvenAfterSpending() {
        String[] days = { "2026-12-01T10:00", "2026-12-07T10:00", "2026-12-14T10:00", "2026-12-21T10:00" };
        for (String day : days) {
            at(day);
            spoons.earn(userId, 50, day);
        }
        spoons.spend(userId, 50, "buy");
        at("2026-12-28T10:00");

        assertThat(spoons.earn(userId, 8, "over").getAmount()).isZero();
        assertThat(spoons.status(userId)).isEqualTo(new SpoonService.Status(150, 0, 50, 200, 200, false, false));
    }

    @Test
    void newMonthClearsBalanceButKeepsCountingTheWeek() {
        // 2026-11-30(월)과 2026-12-01(화)은 같은 주다
        at("2026-11-30T23:59");
        spoons.earn(userId, 45, "november");
        at("2026-12-01T00:00");

        assertThat(spoons.status(userId)).isEqualTo(new SpoonService.Status(0, 45, 50, 0, 200, false, false));
        assertThat(spoons.earn(userId, 8, "december").getAmount()).isEqualTo(5);
        assertThat(spoons.status(userId).balance()).isEqualTo(5);
    }

    @Test
    void spendingNeedsEnoughBalanceAndIsNotRepeated() {
        spoons.earn(userId, 20, "a");
        spoons.spend(userId, 12, "buy:1");
        spoons.spend(userId, 12, "buy:1");

        assertThat(spoons.status(userId).balance()).isEqualTo(8);
        assertThatThrownBy(() -> spoons.spend(userId, 12, "buy:2")).isInstanceOf(RuleException.class)
                .hasMessage("이슬이 4개 모자라요.");
        assertThatThrownBy(() -> spoons.spend(userId, 50, "buy:1")).isInstanceOf(IllegalStateException.class);
        assertThat(spoons.status(userId).balance()).isEqualTo(8);
    }

    @Test
    void simultaneousRequestsNeverPassTheLimitOrTheBalance() throws Exception {
        List<Callable<Object>> earns = new ArrayList<>();
        List<Callable<Object>> spends = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            String key = "together:" + i;
            earns.add(() -> spoons.earn(userId, 12, key));
            spends.add(() -> spoons.spend(userId, 20, "buy-" + key));
        }

        assertThat(Together.run(earns)).allMatch(SpoonEntry.class::isInstance);
        assertThat(spoons.status(userId).balance()).isEqualTo(50);

        assertThat(Together.run(spends)).filteredOn(SpoonEntry.class::isInstance).hasSize(2);
        assertThat(spoons.status(userId).balance()).isEqualTo(10);
    }

}
