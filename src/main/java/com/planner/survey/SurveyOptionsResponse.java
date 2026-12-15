package com.planner.survey;

import java.util.List;

public record SurveyOptionsResponse(List<SituationOption> situations) {

    public record SituationOption(String code, String name, List<PresetLabelView> labels) {
    }

    public record PresetLabelView(String name, String color) {
    }

}
