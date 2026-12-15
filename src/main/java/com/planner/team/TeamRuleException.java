package com.planner.team;

import org.springframework.http.HttpStatus;

public class TeamRuleException extends RuntimeException {

    private final HttpStatus status;

    public TeamRuleException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }

}
