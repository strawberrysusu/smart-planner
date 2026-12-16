package com.planner.label;

import org.springframework.http.HttpStatus;

public class LabelRuleException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final Long dayCount;

    public LabelRuleException(HttpStatus status, String message) {
        this(status, message, null, null);
    }

    public LabelRuleException(HttpStatus status, String message, String code, Long dayCount) {
        super(message);
        this.status = status;
        this.code = code;
        this.dayCount = dayCount;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public Long getDayCount() {
        return dayCount;
    }

}
