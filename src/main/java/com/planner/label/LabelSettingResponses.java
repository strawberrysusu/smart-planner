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

    // 라벨을 만들거나 고칠 때 화면이 보내는 값. 고칠 때는 고치기 칸을 열 때 본 이름과 색(previousName, previousColor)도 꼭 보낸다
    public record LabelRequest(String name, String color, String previousName, String previousColor) {
    }

    // 순서를 바꿀 때 화면이 보내는 값: 내 라벨 번호를 원하는 순서대로 전부(ids)와, 화면이 보던 순서(previousIds)
    public record LabelOrderRequest(List<Long> ids, List<Long> previousIds) {
    }

    // 라벨 규칙에 걸렸을 때의 답에 까닭 이름(code)과 지금 붙은 날짜 수(dayCount, 지우기를 막았을 때만)를 같이 보낸다
    public record LabelConflictResponse(String message, String code, Long dayCount) {
    }

}
