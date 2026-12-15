package com.planner.spoon;

// 성장 단계. 이번 달에 물을 준 횟수로만 정해진다 (0~2번 초기, 3~5번 중기, 6번부터 후기)
public enum KokedamaStage {

    EARLY, MIDDLE, LATE;

    public static KokedamaStage of(int waterUsed) {
        if (waterUsed >= 6) {
            return LATE;
        }
        return waterUsed >= 3 ? MIDDLE : EARLY;
    }

}
