package com.planner.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.planner.auth.MessageResponse;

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
