package com.planner.calendar;

import org.springframework.http.HttpStatus;

import com.planner.common.RuleException;

public class CalendarRuleException extends RuleException {

    public static final String SCHEDULE_CHANGED = "SCHEDULE_CHANGED";

    public static final String DAY_LABEL_CHANGED = "DAY_LABEL_CHANGED";

    public CalendarRuleException(HttpStatus status, String message) {
        this(status, message, null);
    }

    public CalendarRuleException(HttpStatus status, String message, String code) {
        super(status, message, code);
    }
}
