package com.planner.common;

import org.springframework.http.HttpStatus;

// 규칙에 어긋났을 때(개수 초과, 같은 이름, 남의 번호나 없는 번호 등) 추천·면접 연습·목표 서비스가 던지는 예외.
// 던지면 그때까지 한 저장이 모두 취소되고(@Transactional), 컨트롤러가 잡아서 status 와 message 로 답한다.
// (라벨과 팀은 예전부터 같은 일을 하는 LabelRuleException, TeamRuleException 을 따로 쓴다)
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
