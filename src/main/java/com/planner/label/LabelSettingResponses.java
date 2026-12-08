package com.planner.label;

import java.util.List;

// 설정 화면의 "라벨 관리"와 주고받는 값의 모양을 모아 둔 곳
public final class LabelSettingResponses {

    private LabelSettingResponses() {
    }

    // 라벨 하나와, 내 날짜 몇 개에 붙어 있는지 (지울 때 "12일에서도 빠져요"라고 알려 주려고)
    public record LabelSetting(Long id, String name, String color, long dayCount) {
    }

    // 라벨 관리에서 무언가를 바꾼 뒤 돌려주는 값: 바뀐 뒤의 내 라벨 전체와 최대 개수
    public record LabelListResponse(List<LabelSetting> labels, int limit) {
    }

    // 라벨을 만들거나 고칠 때 화면이 보내는 값
    public record LabelRequest(String name, String color) {
    }

    // 순서를 바꿀 때 화면이 보내는 값: 내 라벨 번호를 원하는 순서대로 전부
    public record LabelOrderRequest(List<Long> ids) {
    }

}
