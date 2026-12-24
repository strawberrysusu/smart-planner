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
    void cutoverKeepsSettledDaysAndExistingBadgesOnly() {
        var yesterday = LocalDateTime.parse("2026-12-08T09:00");
        entries.save(new SpoonEntry(userId, "START", 30, 30, "balance:start", yesterday));
        entries.save(new SpoonEntry(userId, "ACTIVITY", 0, 8, "schedule:old", yesterday));
        entries.save(new SpoonEntry(userId, "EVENT", 0, 0, "first:EVENT", yesterday.plusDays(1)));
        assertThat(spoons.begin(userId).growth().sprouts()).isEqualTo(70 + 15);
        spoons.recordFirst(userId, SpoonService.First.TEAM);
        spoons.spend(userId, 30, "purchase");
        assertThat(spoons.begin(userId).marketUnlocked()).isTrue();
        at("2026-12-10T00:00");
        assertThat(spoons.status(userId).growth().sprouts()).isEqualTo(70 + 15 + 40);
    }

    @Test
    void badgesOpenTheShopAndStackWithMilestones() {
        for (int i = 1; i <= 3; i++) {
            at("2026-12-0%dT12:00".formatted(i));
            spoons.recordActivity(userId, 20, "schedule:" + i);
            assertThat(spoons.status(userId).growth().checkedIn()).isTrue();
            assertThat(spoons.status(userId).marketUnlocked()).isTrue();
        }
        at("2026-12-04T00:00");
        assertThat(spoons.status(userId).balance()).isEqualTo(15 + 27);
        assertThat(spoons.status(userId).growth().checkedIn()).isFalse();
        spoons.spend(userId, 42, "purchase");
        assertThat(spoons.status(userId).balance()).isZero();
        assertThat(spoons.status(userId).marketUnlocked()).isTrue();
    }

    @Test
    void activitySettlesOnceAndExcessReducesGrowth() {
        spoons.recordActivity(userId, 20, "schedule:1");
        assertThat(spoons.recordActivity(userId, 20, "schedule:1")).isZero();
        assertThat(spoons.status(userId).growth().projectedSprouts()).isEqualTo(100);
        spoons.recordActivity(userId, 8, "schedule:2");
        assertThat(spoons.status(userId).growth().projectedSprouts()).isEqualTo(60);
        at("2026-12-10T00:00");
        assertThat(spoons.status(userId).growth().sprouts()).isEqualTo(60);
        assertThat(spoons.begin(userId).growth().hydration()).isEqualTo(60);
        assertThat(spoons.status(userId).balance()).isEqualTo(2 + 3 + 4 + 5);
    }

    @Test
    void milestonesAndCalendarResets() {
        for (int i = 1; i <= 21; i++) {
            at("2026-12-%02dT12:00".formatted(i));
            spoons.recordActivity(userId, 20, "schedule:" + i);
        }
        at("2026-12-22T00:00");
        var status = spoons.status(userId);
        assertThat(status.growth().dailySprouts()).isEqualTo(2100);
        assertThat(status.growth().achievementSprouts()).isEqualTo(0);
        assertThat(status.growth().sprouts()).isEqualTo(2100);
        assertThat(status.balance() - status.growth().badgeDew()).isEqualTo(7 * 15 + 3 * 40 + 50 + 150 + 100);
        assertThat(spoons.begin(userId)).isEqualTo(status);
        spoons.spend(userId, 50, "buy");
        at("2027-01-01T00:00");
        var january = spoons.status(userId);
        assertThat(january.balance()).isEqualTo(status.balance() - 50);
        assertThat(january.growth().monthDays()).isZero();
        assertThat(january.growth().badges()).allMatch(b -> b.progress() == 0);
        assertThat(january.growth().badgeDew()).isEqualTo(status.growth().badgeDew());
        assertThat(january.growth().streak()).isZero();
        assertThat(january.growth().sprouts()).isEqualTo(2500);
        assertThat(january.growth().achievements()).isEqualTo(status.growth().achievements());
    }

    @Test
    void incompleteStreaksDoNotStackAndBonusesNeverWater() {
        for (int day : List.of(7, 8, 10, 11, 12)) {
            at("2026-12-%02dT10:00".formatted(day));
            spoons.recordActivity(userId, 20, "schedule:" + day);
        }
        var before = spoons.status(userId).growth();
        assertThat(before.achievementSprouts()).isZero();
        assertThat(before.achievements()).anyMatch(a -> a.id().equals("STREAK") && a.progress() == 2);
        at("2026-12-13T00:00");
        var after = spoons.status(userId).growth();
        assertThat(after.achievementSprouts()).isZero();
        assertThat(after.hydration()).isEqualTo(100);
        assertThat(after.dailySprouts()).isEqualTo(540);
        assertThat(after.sprouts()).isEqualTo(540);
        assertThat(after.milestoneDew()).isEqualTo(55);
    }

    @Test
    void allMonthlyBadgesAreReachableAndStopPayingAtTheirGoals() {
        for (int day = 1; day <= 21; day++) {
            at("2026-12-%02dT12:00".formatted(day));
            for (int points : List.of(2, 8, 10)) {
                spoons.recordActivity(userId, points, "schedule:" + day + ":" + points);
            }
        }
        var status = spoons.status(userId);
        assertThat(status.growth().badges()).allMatch(b -> b.progress() == b.goal());
        assertThat(status.growth().badgeDew()).isEqualTo(371);
        at("2027-01-01T00:00");
        assertThat(spoons.status(userId).growth().badgeDew()).isEqualTo(371);
    }

    @Test
    void badgesSettleAtMonthEndAndPayAgainOnlyForNewCompletions() {
        at("2026-12-31T23:59");
        spoons.recordActivity(userId, 8, "schedule:a");
        spoons.recordActivity(userId, 12, "schedule:b");
        var status = spoons.status(userId);
        assertThat(status.balance()).isEqualTo(2 + 3 + 4 + 5);
        assertThat(status.growth().badges()).hasSize(24).extracting(MonthlyBadges.Badge::id).doesNotHaveDuplicates();
        for (var tier : MonthlyBadges.Tier.values()) {
            assertThat(status.growth().badges()).filteredOn(b -> b.tier() == tier).hasSize(8);
        }
        at("2027-01-01T00:00");
        spoons.spend(userId, 29, "purchase");
        assertThat(spoons.status(userId).balance()).isZero();
        assertThat(spoons.recordActivity(userId, 8, "schedule:a")).isZero();
        assertThat(spoons.status(userId).growth().badges()).allMatch(b -> b.progress() == 0);
        spoons.recordActivity(userId, 8, "schedule:c");
        assertThat(spoons.status(userId).balance()).isEqualTo(2);
        assertThatThrownBy(() -> spoons.spend(userId, 3, "over")).isInstanceOf(RuleException.class);
    }

    @Test
    void presetsActivateTomorrowOrNextMonday() {
        assertThatThrownBy(() -> spoons.target(userId, "1", "TOMORROW")).isInstanceOf(RuleException.class);
        var pending = spoons.target(userId, "LIGHT", "TOMORROW").growth();
        assertThat(pending.target()).isEqualTo(20);
        assertThat(pending.pendingTarget()).isEqualTo(15);
        assertThatThrownBy(() -> spoons.target(userId, "FULL", "NEXT_WEEK")).isInstanceOf(RuleException.class);
        at("2026-12-10T00:00");
        assertThat(spoons.target(userId, "FULL", "NEXT_WEEK").growth().target()).isEqualTo(15);
        at("2026-12-13T23:59");
        assertThat(spoons.status(userId).growth().target()).isEqualTo(15);
        at("2026-12-14T00:00");
        assertThat(spoons.status(userId).growth().target()).isEqualTo(30);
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
        assertThat(spoons.status(userId).balance()).isEqualTo(57);

        assertThat(Together.run(spends)).filteredOn(SpoonEntry.class::isInstance).hasSize(2);
        assertThat(spoons.status(userId).balance()).isEqualTo(17);
    }

}
