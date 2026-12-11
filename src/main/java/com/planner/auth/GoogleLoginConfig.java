package com.planner.auth;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** A public Web client ID, never a client secret. No default ID and no issuer/JWKS override. */
@Component
public final class GoogleLoginConfig {
    private final String clientId;

    @Autowired
    public GoogleLoginConfig() { this(System.getenv("GOOGLE_CLIENT_ID")); }

    public GoogleLoginConfig(String value) {
        this.clientId = value != null && value.length() <= 255
                && value.matches("[0-9]+(?:-[A-Za-z0-9]+)?\\.apps\\.googleusercontent\\.com") ? value : "";
    }

    public boolean enabled() { return !clientId.isEmpty(); }
    public String clientId() { return clientId; }
}
