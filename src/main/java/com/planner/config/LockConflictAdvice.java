package com.planner.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.planner.auth.MessageResponse;

// 모든 컨트롤러에 공통으로 걸리는 오류 처리 하나.
// 두 요청이 같은 줄들을 서로 다른 순서로 잠그려다 둘 다 멈추면(교착, MySQL 1213) DB 가 한쪽을 실패시키고,
// 잠금을 너무 오래 기다려도(MySQL 1205, 테스트용 H2 의 잠금 대기 시간 초과) 실패한다.
// 예전에는 이것이 그대로 500 "요청을 처리하지 못했습니다"가 되었다 (독립 리뷰 B3). 데이터는 그대로이고
// 다시 하면 되는 일이므로, 409 와 "잠시 후 다시" 안내로 답한다. 잠금 순서를 맞춰서 생기지 않게 하는 것이 먼저이고, 이것은 마지막 안전장치다
@RestControllerAdvice
public class LockConflictAdvice {

    private static final Logger log = LoggerFactory.getLogger(LockConflictAdvice.class);

    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<MessageResponse> lockFailed(PessimisticLockingFailureException e) {
        log.warn("잠금이 겹쳐서 요청 하나를 처리하지 못했습니다: {}", e.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new MessageResponse("다른 요청과 겹쳐서 처리하지 못했습니다. 잠시 후 다시 해 주세요."));
    }

}
