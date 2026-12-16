package com.planner.spoon;

// 성장 단계. 이번 달에 물을 준 횟수로만 정해진다 (0~2번 초기, 3~5번 중기, 6번부터 후기).
// RESTING 은 물도 색도 액세서리도 쓰지 않고 지나간 달이며, 선반에서만 쓴다
public enum KokedamaStage {

    RESTING, EARLY, MIDDLE, LATE;

    public static KokedamaStage of(int waterUsed) {
        if (waterUsed >= 6) {
            return LATE;
        }
        return waterUsed >= 3 ? MIDDLE : EARLY;
    }

}
