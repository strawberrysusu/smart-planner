package com.planner.task;

import org.springframework.http.HttpStatus;

public class TaskRuleException extends RuntimeException {

    private final HttpStatus status;

    public TaskRuleException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }

}
