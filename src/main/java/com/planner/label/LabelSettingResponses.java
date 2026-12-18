package com.planner.label;

import java.util.List;

public final class LabelSettingResponses {

    private LabelSettingResponses() {
    }

    public record LabelSetting(Long id, String name, String color, long dayCount, long scheduleCount) {
    }

    public record LabelListResponse(List<LabelSetting> labels, int limit) {
    }

    public record LabelRequest(String name, String color, String previousName, String previousColor, String requestId) {
    }

    public record LabelOrderRequest(List<Long> ids, List<Long> previousIds) {
    }

    public record LabelConflictResponse(String message, String code, Long dayCount) {
    }

}
