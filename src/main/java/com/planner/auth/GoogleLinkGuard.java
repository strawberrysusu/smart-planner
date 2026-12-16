package com.planner.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@FunctionalInterface
public interface GoogleLinkGuard {
    boolean authorize(HttpServletRequest request, HttpServletResponse response) throws Exception;
}
