package com.planner.auth;

/** Only returned after signature and ID token claims validation. Never contains the credential. */
public record VerifiedGoogleIdentity(String subject, String verifiedEmail, String nonce) {}
