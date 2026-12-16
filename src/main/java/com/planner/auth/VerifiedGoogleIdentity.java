package com.planner.auth;

public record VerifiedGoogleIdentity(String subject, String verifiedEmail, String nonce) {}
