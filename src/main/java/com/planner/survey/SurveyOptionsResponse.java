// ====================================================================================
// 이 파일 한눈에 보기: SurveyOptionsResponse.java
// ====================================================================================
// [한마디로]
// 설문 화면이 처음 열릴 때 서버가 내주는 영수증 양식이에요. "고를 수 있는 상황들"과, 상황마다
// 미리 정해 둔 기본 라벨(이름과 색)이 들어 있어요. 식당으로 치면 메뉴판을 적어 둔 종이예요.
//
// [왜 필요한가요]
// 설문 화면이 상황 목록을 화면 코드에 따로 적어 두면 서버의 목록과 어긋날 수 있어요.
// 서버가 목록을 내려 주면 두 곳이 늘 같아요.
//
// [사이트에서 언제 실행되나요]
// 설문 화면이 열리면 화면(SurveyForm.tsx)이 GET /api/survey/options 를 불러요.
// 그 답이 이 양식이에요.
//
// [앞뒤로 이어지는 파일]
// SurveyService 의 situationOptions 가 만들어요 → SurveyController 의 options 가 감싸서 돌려줘요
// → 이 양식이 JSON 으로 바뀌어 화면에 가요.
//
// [이 파일에 나오는 낯선 말]
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
// - 라벨: 일정에 붙이는 이름표예요. (예: 이름 "수업", 색 "blue")
// - `List<String>` 의 `< >`: 상자에 무엇을 담는지 적는 표시예요. 이것은 "글자들의 목록"이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.survey 폴더(패키지)에 있어요. 가입 뒤 처음 보는 설문에 관한 것을 모아 둔 곳이에요.
package com.planner.survey;

// List: 여러 개를 줄 세워 담는 목록 (자바 기본 도구)
import java.util.List;

// 설문 화면이 처음에 받아 가는 값: 고를 수 있는 상황들과, 상황마다의 기본 라벨.
//
// (문법) record 는 칸 이름만 적으면 되는 상자예요. 아래 칸 하나(situations)는
// "상황 하나(SituationOption)들의 목록"이에요.
public record SurveyOptionsResponse(List<SituationOption> situations) {

    // 상황 하나. code = 저장할 때 보내는 영어 이름, name = 화면에 보이는 한국어 이름.
    // labels 는 그 상황을 골랐을 때 받게 될 기본 라벨들이에요.
    // (문법) record 안에 record 를 또 적을 수 있어요. 이 양식 안에서만 쓰는 작은 양식이에요.
    // 예: code "STUDENT", name "대학생", labels 는 아래 PresetLabelView 들의 목록
    public record SituationOption(String code, String name, List<PresetLabelView> labels) {
    }

    // 기본 라벨 하나 (이름과 색). 색은 "blue" 같은 색 이름이고, 실제 색은 화면이 정해요.
    public record PresetLabelView(String name, String color) {
    }

}
