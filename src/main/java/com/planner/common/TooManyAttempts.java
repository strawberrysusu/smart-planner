package com.planner.common;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.planner.auth.MessageResponse;

public final class TooManyAttempts {

    private TooManyAttempts() {
    }

    public static ResponseEntity<MessageResponse> answer(Duration wait, String what) {
        long seconds = wait.toSeconds() + (wait.toNanosPart() > 0 ? 1 : 0);
        seconds = Math.max(1, seconds);
        long minutes = (seconds + 59) / 60;
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds))
                .body(new MessageResponse(what + " " + minutes + "분 뒤에 다시 시도해 주세요."));
    }

}
