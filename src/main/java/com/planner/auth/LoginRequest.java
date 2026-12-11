package com.planner.auth;

// The new UI sends true by default. Old clients without a shared-device choice stay session-only.
public record LoginRequest(String email, String password, Boolean rememberMe) {
}
