package com.planner.survey;

import java.util.List;

// 설문 화면이 처음에 받아 가는 값: 고를 수 있는 상황들과, 상황마다의 기본 라벨
public record SurveyOptionsResponse(List<SituationOption> situations) {

    // 상황 하나. code = 저장할 때 보내는 영어 이름, name = 화면에 보이는 한국어 이름
    public record SituationOption(String code, String name, List<PresetLabelView> labels) {
    }

    // 기본 라벨 하나 (이름과 색)
    public record PresetLabelView(String name, String color) {
    }

}
