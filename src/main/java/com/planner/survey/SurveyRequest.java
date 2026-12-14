// ====================================================================================
// 이 파일 한눈에 보기: SurveyRequest.java
// ====================================================================================
// [한마디로]
// 가입 뒤 설문 화면이 서버로 보내는 주문서 양식이에요. "내 상황"과 "혼자 쓸지 팀으로 쓸지",
// 딱 두 칸이 있어요.
//
// [왜 필요한가요]
// 화면이 보낸 JSON 글자를 자바가 다룰 수 있는 객체로 받으려면 칸 이름이 정해진 양식이 있어야 해요.
//
// [사이트에서 언제 실행되나요]
// 설문 화면에서 상황과 쓰는 방식을 골라 보내면, SurveyController 의 submit 메서드가
// 이 양식으로 받아요. 화면은 {"situation":"STUDENT","useType":"SOLO"} 처럼 보내요.
//
// [앞뒤로 이어지는 파일]
// 화면(SurveyForm.tsx) → SurveyController 의 submit → 이 양식
//
// [이 파일에 나오는 낯선 말]
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을 짝지어 적어요.
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.survey 폴더(패키지)에 있어요. 가입 뒤 처음 보는 설문에 관한 것을 모아 둔 곳이에요.
package com.planner.survey;

// 설문 결과로 화면이 보내는 값 두 개.
// 두 칸 모두 글자(String)로 받아요. 목록에 있는 값인지는 이 양식이 아니라
// SurveyController 가 Situation.find, UseType.find 로 확인해요.
//
// (문법) record SurveyRequest(String situation, String useType) 는 "situation 과 useType 이라는
// 글자 칸 두 개를 가진 상자"를 만들어요. situation 은 "STUDENT" 같은 상황의 영어 이름,
// useType 은 "SOLO"(혼자) 또는 "TEAM"(팀) 같은 글자가 들어와요.
public record SurveyRequest(String situation, String useType) {
}
