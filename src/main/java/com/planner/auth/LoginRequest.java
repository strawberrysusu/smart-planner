package com.planner.auth;

public record LoginRequest(String email, String password, Boolean rememberMe) {
}
