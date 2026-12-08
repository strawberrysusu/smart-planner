package com.planner.survey;

// 설문 결과로 화면이 보내는 값 두 개
public record SurveyRequest(String situation, String useType) {
}
