package com.planner.spoon;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.Collection;
import java.util.Map;

// 스푼 규칙의 숫자와 계산. DB 를 쓰지 않으므로 규칙만 따로 확인할 수 있다
public final class SpoonPolicy {

    public static final int WEEKLY_LIMIT = 50;
    public static final int MONTHLY_LIMIT = 200;

    // 기획에서 정한 라벨 이름별 기본 보상
    private static final Map<String, Integer> PLANNED_REWARDS = Map.of(
            "공부", 3, "운동", 4, "집안일", 2, "과제", 4, "면접", 8, "휴식", 2);
    // 기획에 없는 라벨(수업, 출근, 직접 만든 이름 등)의 기본 보상
    private static final int OTHER_REWARD = 2;

    private SpoonPolicy() {
    }

    // 라벨 하나의 기본 보상과, 사용자가 고칠 수 있는 범위
    public record RewardRule(int basic, int min, int max) {

        public boolean allows(int reward) {
            return reward >= min && reward <= max;
        }

        // 고친 값이 없으면 기본값. 라벨 이름을 바꿔 범위가 달라졌으면 새 범위 안으로 맞춘다
        public int rewardOf(Integer changed) {
            return changed == null ? basic : Math.max(min, Math.min(max, changed));
        }
    }

    // 기본값이 1~3이면 1~5, 4~6이면 2~8, 7~10이면 4~12 사이에서 고칠 수 있다
    public static RewardRule ruleOf(String labelName) {
        int basic = PLANNED_REWARDS.getOrDefault(labelName, OTHER_REWARD);
        if (basic <= 3) {
            return new RewardRule(basic, 1, 5);
        }
        return basic <= 6 ? new RewardRule(basic, 2, 8) : new RewardRule(basic, 4, 12);
    }

    // 일정 하나의 보상. 라벨이 여러 개면 가장 높은 것 하나만 주고, 라벨이 없으면 주지 않는다.
    public static int combine(Collection<Integer> labelRewards) {
        return labelRewards.stream().mapToInt(Integer::intValue).max().orElse(0);
    }

    // 그 날짜가 속한 주의 월요일. 주간 한도는 월요일에 새로 시작한다
    public static LocalDate weekStart(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    // 그 날짜가 속한 달 (예: 2026-12). 월간 한도와 잔액은 매월 1일에 새로 시작한다
    public static String monthKey(LocalDate date) {
        return YearMonth.from(date).toString();
    }

    // 실제로 줄 스푼. 주간과 월간 한도 중 적게 남은 쪽까지만 준다
    public static int grant(int reward, long earnedThisWeek, long earnedThisMonth) {
        long room = Math.min(WEEKLY_LIMIT - earnedThisWeek, MONTHLY_LIMIT - earnedThisMonth);
        return (int) Math.max(0, Math.min(reward, room));
    }

}
