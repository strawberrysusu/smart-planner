package com.planner.label;

import java.util.List;

public final class LabelSettingResponses {

    private LabelSettingResponses() {
    }

    // scheduleCount = 이 라벨을 붙인 일정 수, spoonReward = 완료하면 받을 스푼, spoonMin~spoonMax = 고칠 수 있는 범위
    public record LabelSetting(Long id, String name, String color, long dayCount, long scheduleCount, int spoonReward,
            int spoonMin, int spoonMax) {
    }

    // other = 번호가 -1인 '기타'. 목록에 저장된 라벨이 아니라서 따로 보낸다
    public record LabelListResponse(List<LabelSetting> labels, LabelSetting other, int limit) {
    }

    public record LabelRequest(String name, String color, String previousName, String previousColor, String requestId) {
    }

    // 라벨의 보상 스푼을 바꿀 때 화면이 보내는 값
    public record LabelSpoonRequest(Integer reward) {
    }

    public record LabelOrderRequest(List<Long> ids, List<Long> previousIds) {
    }

    public record LabelConflictResponse(String message, String code, Long dayCount) {
    }

}
