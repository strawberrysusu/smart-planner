package com.planner.auth;

public record SignupRequest(String email, String password, String nickname) {
}
