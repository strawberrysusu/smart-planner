package com.planner.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Applies the protected API interceptor chain only to the authenticated purpose of /nonce. */
@FunctionalInterface
public interface GoogleLinkGuard {
    boolean authorize(HttpServletRequest request, HttpServletResponse response) throws Exception;
}
