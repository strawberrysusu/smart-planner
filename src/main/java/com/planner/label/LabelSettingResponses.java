package com.planner.label;

import java.util.List;

public final class LabelSettingResponses {

    private LabelSettingResponses() {
    }

    public record LabelSetting(Long id, String name, String color, long dayCount, long scheduleCount, int spoonReward,
            int spoonMin, int spoonMax) {
    }

    // id -1인 '기타'는 저장된 라벨이 아니라 따로 보낸다.
    public record LabelListResponse(List<LabelSetting> labels, LabelSetting other, int limit, int nameMax) {
    }

    public record LabelRequest(String name, String color, String previousName, String previousColor, String requestId) {
    }

    public record LabelSpoonRequest(Integer reward) {
    }

    public record LabelOrderRequest(List<Long> ids, List<Long> previousIds) {
    }

    public record LabelConflictResponse(String message, String code, Long dayCount) {
    }

}
