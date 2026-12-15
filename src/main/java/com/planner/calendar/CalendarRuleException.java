package com.planner.calendar;

import org.springframework.http.HttpStatus;

public class CalendarRuleException extends RuntimeException {

    public static final String SCHEDULE_CHANGED = "SCHEDULE_CHANGED";

    public static final String DAY_LABEL_CHANGED = "DAY_LABEL_CHANGED";

    private final HttpStatus status;
    private final String code;

    public CalendarRuleException(HttpStatus status, String message) {
        this(status, message, null);
    }

    public CalendarRuleException(HttpStatus status, String message, String code) {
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
