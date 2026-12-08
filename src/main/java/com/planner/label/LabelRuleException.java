package com.planner.label;

import org.springframework.http.HttpStatus;

// 라벨 규칙에 어긋났을 때(개수 초과, 같은 이름, 없는 라벨 등) LabelService 가 던지는 예외.
// 던지면 그때까지 한 저장이 모두 취소되고(@Transactional), LabelController 가 잡아서 status 와 message 로 답한다
public class LabelRuleException extends RuntimeException {

    private final HttpStatus status;

    public LabelRuleException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }

}
