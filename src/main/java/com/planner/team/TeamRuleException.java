package com.planner.team;

import org.springframework.http.HttpStatus;

// 팀 규칙에 어긋났을 때(없는 초대 코드, 이미 팀에 있음, 화면이 보던 팀과 지금 팀이 다름) TeamService 가 던지는 예외.
// 던지면 그때까지 한 저장이 모두 취소되고(@Transactional), TeamController 가 잡아서 status 와 message 로 답한다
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
