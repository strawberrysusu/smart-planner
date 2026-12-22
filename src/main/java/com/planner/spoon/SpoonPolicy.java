package com.planner.spoon;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;

public final class SpoonPolicy {

    private static final Map<String, Integer> PLANNED_REWARDS = Map.of(
            "공부", 3, "운동", 4, "집안일", 2, "과제", 4, "면접", 8, "휴식", 2);
    private static final int OTHER_REWARD = 2;
    // 직접 적은 이름이 무엇이든 보상은 '기타' 하나다.
    public static final String OTHER_LABEL = "기타";

    private SpoonPolicy() {
    }

    public record RewardRule(int basic, int min, int max) {

        public boolean allows(int reward) {
            return reward >= min && reward <= max;
        }

        // 라벨 이름이 바뀌어 범위가 달라졌으면 새 범위에 맞춘다.
        public int rewardOf(Integer changed) {
            return changed == null ? basic : Math.max(min, Math.min(max, changed));
        }
    }

    public static RewardRule ruleOf(String labelName) {
        int basic = PLANNED_REWARDS.getOrDefault(labelName, OTHER_REWARD);
        if (basic <= 3) {
            return new RewardRule(basic, 1, 5);
        }
        return basic <= 6 ? new RewardRule(basic, 2, 8) : new RewardRule(basic, 4, 12);
    }

    public static LocalDate weekStart(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public static String monthKey(LocalDate date) {
        return YearMonth.from(date).toString();
    }

}
