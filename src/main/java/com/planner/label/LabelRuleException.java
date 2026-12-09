package com.planner.label;

import org.springframework.http.HttpStatus;

// 라벨 규칙에 어긋났을 때(개수 초과, 같은 이름, 없는 라벨 등) LabelService 가 던지는 예외.
// 던지면 그때까지 한 저장이 모두 취소되고(@Transactional), LabelController 가 잡아서 status 와 message 로 답한다.
// code 는 화면이 까닭을 알아보는 짧은 이름(없으면 null), dayCount 는 지우기를 막았을 때의 "지금 붙은 날짜 수"(없으면 null)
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
