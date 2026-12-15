package com.planner.label;

public record LabelResponse(Long id, String name, String color) {

    public static LabelResponse from(Label label) {
        return new LabelResponse(label.getId(), label.getName(), label.getColor());
    }

}
