package com.planner.common;

import org.springframework.http.HttpStatus;

public class RuleException extends RuntimeException {

    private final HttpStatus status;

    public RuleException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }

}
