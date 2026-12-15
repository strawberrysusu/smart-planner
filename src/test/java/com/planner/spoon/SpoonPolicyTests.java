package com.planner.spoon;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.planner.spoon.SpoonPolicy.RewardRule;

// 기획에서 정한 숫자와 계산이 그대로인지 확인한다
class SpoonPolicyTests {

    @Test
    void rewardsAndRangesFollowThePlan() {
        assertThat(SpoonPolicy.ruleOf("공부")).isEqualTo(new RewardRule(3, 1, 5));
        assertThat(SpoonPolicy.ruleOf("운동")).isEqualTo(new RewardRule(4, 2, 8));
        assertThat(SpoonPolicy.ruleOf("집안일")).isEqualTo(new RewardRule(2, 1, 5));
        assertThat(SpoonPolicy.ruleOf("과제")).isEqualTo(new RewardRule(4, 2, 8));
        assertThat(SpoonPolicy.ruleOf("면접")).isEqualTo(new RewardRule(8, 4, 12));
        assertThat(SpoonPolicy.ruleOf("휴식")).isEqualTo(new RewardRule(2, 1, 5));
        // 기획에 없는 라벨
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
    void severalLabelsPayOnlyTheHighest() {
        assertThat(SpoonPolicy.combine(List.of(3, 4))).isEqualTo(4);
        assertThat(SpoonPolicy.combine(List.of())).isZero();
    }

    @Test
    void pricesFollowThePlan() {
        assertThat(SpoonShopItem.values()).extracting(SpoonShopItem::price).containsExactly(12, 20, 30, 30, 40, 40,
                50, 50);
    }

    @Test
    void grantsOnlyWhatIsLeftUnderBothLimits() {
        assertThat(SpoonPolicy.grant(8, 0, 0)).isEqualTo(8);
        assertThat(SpoonPolicy.grant(8, 47, 100)).isEqualTo(3);
        assertThat(SpoonPolicy.grant(8, 10, 198)).isEqualTo(2);
        assertThat(SpoonPolicy.grant(8, 50, 100)).isZero();
        assertThat(SpoonPolicy.grant(8, 0, 200)).isZero();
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
