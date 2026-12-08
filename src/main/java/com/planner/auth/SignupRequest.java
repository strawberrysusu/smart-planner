package com.planner.auth;

// 가입할 때 화면이 보내는 값 세 개를 담는 상자
public record SignupRequest(String email, String password, String nickname) {
}
