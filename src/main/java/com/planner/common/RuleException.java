package com.planner.common;

import org.springframework.http.HttpStatus;

public class RuleException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public RuleException(HttpStatus status, String message) {
        this(status, message, null);
    }

    protected RuleException(HttpStatus status, String message, String code) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
