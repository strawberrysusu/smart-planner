package com.planner.auth;

import java.time.Instant;

public record VerifiedGoogleIdentity(String subject, String verifiedEmail, String nonce, Instant issuedAt) {}
