package com.planner.spoon;

// RESTING은 아무것도 쓰지 않고 지나간 달로, 선반에서만 쓴다.
public enum KokedamaStage {

    RESTING, EARLY, MIDDLE, LATE;

    static final int STUDENT = 700;
    static final int ADULT = 2100;

    public static KokedamaStage of(int sprouts) {
        if (sprouts >= ADULT) {
            return LATE;
        }
        return sprouts >= STUDENT ? MIDDLE : EARLY;
    }

}
