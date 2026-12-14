package com.planner.task;

import org.springframework.http.HttpStatus;

// 할 일 규칙에 걸렸을 때 던지는 예외. 컨트롤러가 상태 코드와 안내 문장으로 바꿔 화면에 보낸다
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
