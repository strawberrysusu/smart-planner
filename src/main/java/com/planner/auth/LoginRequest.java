package com.planner.auth;

// 로그인할 때 화면이 보내는 값 두 개를 담는 상자
public record LoginRequest(String email, String password) {
}
