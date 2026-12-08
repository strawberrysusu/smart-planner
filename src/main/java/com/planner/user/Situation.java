package com.planner.user;

// 설문에서 고를 수 있는 "내 상황" 목록.
// DB에는 영어 이름(SHIFT_WORKER 등)이 글자로 저장되고, 화면에는 한국어 이름이 보인다.
// 상황마다 다른 기본 라벨은 여기가 아니라 DB의 preset_labels 표에 있다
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

    // 화면이 보낸 글자가 목록에 있는 상황이면 그 상황을, 없으면 null 을 돌려준다
    public static Situation find(String code) {
        for (Situation situation : values()) {
            if (situation.name().equals(code)) {
                return situation;
            }
        }
        return null;
    }

}
