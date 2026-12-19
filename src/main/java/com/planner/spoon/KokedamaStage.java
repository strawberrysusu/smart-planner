package com.planner.spoon;

// RESTING은 아무것도 쓰지 않고 지나간 달로, 선반에서만 쓴다.
public enum KokedamaStage {

    RESTING, EARLY, MIDDLE, LATE;

    public static KokedamaStage of(int waterUsed) {
        if (waterUsed >= 6) {
            return LATE;
        }
        return waterUsed >= 3 ? MIDDLE : EARLY;
    }

}
