package com.planner.spoon;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.planner.spoon.SpoonPolicy.RewardRule;

class SpoonPolicyTests {

    @Test
    void rewardsAndRangesFollowThePlan() {
        assertThat(SpoonPolicy.ruleOf("공부")).isEqualTo(new RewardRule(3, 1, 5));
        assertThat(SpoonPolicy.ruleOf("운동")).isEqualTo(new RewardRule(4, 2, 8));
        assertThat(SpoonPolicy.ruleOf("집안일")).isEqualTo(new RewardRule(2, 1, 5));
        assertThat(SpoonPolicy.ruleOf("과제")).isEqualTo(new RewardRule(4, 2, 8));
        assertThat(SpoonPolicy.ruleOf("면접")).isEqualTo(new RewardRule(8, 4, 12));
        assertThat(SpoonPolicy.ruleOf("휴식")).isEqualTo(new RewardRule(2, 1, 5));
        assertThat(SpoonPolicy.ruleOf("출근")).isEqualTo(new RewardRule(2, 1, 5));
    }

    @Test
    void changedRewardIsKeptInsideTheRangeOfTheCurrentName() {
        assertThat(SpoonPolicy.ruleOf("면접").rewardOf(null)).isEqualTo(8);
        assertThat(SpoonPolicy.ruleOf("면접").rewardOf(10)).isEqualTo(10);
        assertThat(SpoonPolicy.ruleOf("면접").rewardOf(1)).isEqualTo(4);
        assertThat(SpoonPolicy.ruleOf("공부").rewardOf(12)).isEqualTo(5);
    }

    @Test
    void symmetricPayoutsIncludeExactBoundaries() {
        int[] distances = {0, 15, 16, 35, 36, 60, 61, 100};
        int[] payouts = {100, 100, 70, 70, 40, 40, 10, 10};
        for (int i = 0; i < distances.length; i++) {
            assertThat(Balance.payout(100 + distances[i], 100)).isEqualTo(payouts[i]);
            assertThat(Balance.payout(100 - distances[i], 100)).isEqualTo(payouts[i]);
        }
    }

    @Test
    void weekStartsOnMondayAndMonthOnTheFirst() {
        // 2026-11-30 은 월요일, 2026-12-06 은 일요일
        assertThat(SpoonPolicy.weekStart(LocalDate.of(2026, 11, 30))).isEqualTo("2026-11-30");
        assertThat(SpoonPolicy.weekStart(LocalDate.of(2026, 12, 6))).isEqualTo("2026-11-30");
        assertThat(SpoonPolicy.weekStart(LocalDate.of(2026, 12, 7))).isEqualTo("2026-12-07");
        assertThat(SpoonPolicy.monthKey(LocalDate.of(2026, 11, 30))).isEqualTo("2026-11");
        assertThat(SpoonPolicy.monthKey(LocalDate.of(2026, 12, 1))).isEqualTo("2026-12");
    }

}
