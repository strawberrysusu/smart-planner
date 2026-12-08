package com.planner.user;

// 설문에서 고르는 "어떻게 쓸지". 혼자 쓰거나, 팀과 같이 쓰거나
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

    // 화면이 보낸 글자가 목록에 있으면 그 값을, 없으면 null 을 돌려준다
    public static UseType find(String code) {
        for (UseType useType : values()) {
            if (useType.name().equals(code)) {
                return useType;
            }
        }
        return null;
    }

}
