package com.planner.label;

// 화면에 돌려주는 라벨 하나
public record LabelResponse(Long id, String name, String color) {

    public static LabelResponse from(Label label) {
        return new LabelResponse(label.getId(), label.getName(), label.getColor());
    }

}
