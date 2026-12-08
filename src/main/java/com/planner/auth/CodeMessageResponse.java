package com.planner.auth;

// 안내 문장과 함께 "까닭의 짧은 이름"(code)을 돌려줄 때 쓰는 상자. {"message":"...","code":"..."} 모양으로 나간다.
// 화면은 code 를 보고 할 일을 고른다 (예: SCHEDULE_CHANGED 면 그 달을 다시 받아 온다). code 가 필요 없으면 MessageResponse 를 쓴다
public record CodeMessageResponse(String message, String code) {
}
