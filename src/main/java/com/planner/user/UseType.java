package com.planner.user;

public enum UseType {

    SOLO("혼자 쓰기"),
    TEAM("팀과 같이 쓰기");

    private final String koreanName;

    UseType(String koreanName) {
        this.koreanName = koreanName;
    }

    public String getKoreanName() {
        return koreanName;
    }

    public static UseType find(String code) {
        for (UseType useType : values()) {
            if (useType.name().equals(code)) {
                return useType;
            }
        }
        return null;
    }

}
