package com.planner.user;

public enum Situation {

    SHIFT_WORKER("교대 근무"),
    STUDENT("대학생"),
    OFFICE_WORKER("직장인"),
    JOB_SEEKER("취업 준비 중");

    private final String koreanName;

    Situation(String koreanName) {
        this.koreanName = koreanName;
    }

    public String getKoreanName() {
        return koreanName;
    }

    public static Situation find(String code) {
        for (Situation situation : values()) {
            if (situation.name().equals(code)) {
                return situation;
            }
        }
        return null;
    }

}
