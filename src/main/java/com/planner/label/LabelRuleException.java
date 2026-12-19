package com.planner.label;

import org.springframework.http.HttpStatus;

import com.planner.common.RuleException;

public class LabelRuleException extends RuleException {

    private final Long dayCount;

    public LabelRuleException(HttpStatus status, String message) {
        this(status, message, null, null);
    }

    public LabelRuleException(HttpStatus status, String message, String code, Long dayCount) {
        super(status, message, code);
        this.dayCount = dayCount;
    }

    public Long getDayCount() {
        return dayCount;
    }
}
