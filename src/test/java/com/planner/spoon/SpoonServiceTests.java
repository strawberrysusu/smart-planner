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

    @Autowired private SpoonEntryRepository entries;

    private void credit(int amount) {
        entries.save(new SpoonEntry(userId, "EARN", amount, amount, UUID.randomUUID().toString(),
                LocalDateTime.ofInstant(now, TimeConfig.ZONE)));
    }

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
        credit(25);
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
        assertThat(after.growth().activity()).isZero();
        at("2026-12-14T00:00");
        assertThat(spoons.status(userId).hasWeeklySetback()).isFalse();
    }

    @Test
    void activitySettlesOnceAndExcessReducesGrowth() {
        spoons.recordActivity(userId, 10, "schedule:1");
        assertThat(spoons.recordActivity(userId, 10, "schedule:1")).isZero();
        assertThat(spoons.status(userId).growth().projectedSprouts()).isEqualTo(100);
        spoons.recordActivity(userId, 4, "schedule:2");
        assertThat(spoons.status(userId).growth().projectedSprouts()).isEqualTo(40);
        at("2026-12-10T00:00");
        assertThat(spoons.status(userId).growth().sprouts()).isEqualTo(40);
        assertThat(spoons.begin(userId).growth().hydration()).isEqualTo(40);
        assertThat(spoons.status(userId).balance()).isZero();
    }

    @Test
    void milestonesAndCalendarResets() {
        for (int i = 1; i <= 21; i++) {
            at("2026-12-%02dT12:00".formatted(i));
            spoons.recordActivity(userId, 10, "schedule:" + i);
        }
        at("2026-12-22T00:00");
        var status = spoons.status(userId);
        assertThat(status.growth().dailySprouts()).isEqualTo(2100);
        assertThat(status.growth().achievementSprouts()).isEqualTo(25 + 40 + 75);
        assertThat(status.growth().sprouts()).isEqualTo(2240);
        assertThat(status.balance()).isEqualTo(7 * 15 + 3 * 40 + 50 + 150 + 100);
        assertThat(spoons.begin(userId)).isEqualTo(status);
        spoons.spend(userId, 50, "buy");
        at("2027-01-01T00:00");
        var january = spoons.status(userId);
        assertThat(january.balance()).isEqualTo(status.balance() - 50);
        assertThat(january.growth().monthDays()).isZero();
        assertThat(january.growth().streak()).isZero();
        assertThat(january.growth().sprouts()).isEqualTo(2340);
        assertThat(january.growth().achievements()).isEqualTo(status.growth().achievements());
    }

    @Test
    void incompleteStreaksDoNotStackAndBonusesNeverWater() {
        for (int day : List.of(7, 8, 10, 11, 12)) {
            at("2026-12-%02dT10:00".formatted(day));
            spoons.recordActivity(userId, 10, "schedule:" + day);
        }
        var before = spoons.status(userId).growth();
        assertThat(before.achievementSprouts()).isZero();
        assertThat(before.achievements()).anyMatch(a -> a.id().equals("STREAK") && a.progress() == 2);
        at("2026-12-13T00:00");
        var after = spoons.status(userId).growth();
        assertThat(after.achievementSprouts()).isEqualTo(65);
        assertThat(after.hydration()).isEqualTo(100);
        assertThat(after.dailySprouts()).isEqualTo(510);
        assertThat(after.sprouts()).isEqualTo(575);
        assertThat(after.milestoneDew()).isEqualTo(55);
    }

    @Test
    void targetActivatesTomorrowThenLocksForSevenDays() {
        assertThatThrownBy(() -> spoons.target(userId, 0)).isInstanceOf(RuleException.class);
        var pending = spoons.target(userId, 15).growth();
        assertThat(pending.target()).isEqualTo(10);
        assertThat(pending.pendingTarget()).isEqualTo(15);
        assertThatThrownBy(() -> spoons.target(userId, 20)).isInstanceOf(RuleException.class);
        at("2026-12-10T00:00");
        assertThat(spoons.status(userId).growth().target()).isEqualTo(15);
        at("2026-12-16T23:59");
        assertThatThrownBy(() -> spoons.target(userId, 20)).isInstanceOf(RuleException.class);
        at("2026-12-17T00:00");
        assertThat(spoons.target(userId, 20).growth().pendingTarget()).isEqualTo(20);
    }

    @Test
    void spendingNeedsEnoughBalanceAndIsNotRepeated() {
        credit(20);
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
            earns.add(() -> spoons.recordActivity(userId, 12, "same"));
            spends.add(() -> spoons.spend(userId, 20, "buy-" + key));
        }

        credit(50);
        assertThat(Together.run(earns)).filteredOn(Integer.valueOf(12)::equals).hasSize(1);
        assertThat(spoons.status(userId).balance()).isEqualTo(50);

        assertThat(Together.run(spends)).filteredOn(SpoonEntry.class::isInstance).hasSize(2);
        assertThat(spoons.status(userId).balance()).isEqualTo(10);
    }

}
