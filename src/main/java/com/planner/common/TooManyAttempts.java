package com.planner.common;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.planner.auth.MessageResponse;

// 429 (시도가 너무 많음) 답을 만든다. 로그인, 비밀번호 바꾸기, 초대 코드 넣기가 같이 쓴다.
// 몇 분 뒤에 다시 하면 되는지 문장으로 알려 주고, 같은 내용을 초 단위로 Retry-After 머리글에도 적는다
public final class TooManyAttempts {

    private TooManyAttempts() {
    }

    // what = 앞 문장. 예: "로그인 시도가 너무 많습니다." → "로그인 시도가 너무 많습니다. 15분 뒤에 다시 시도해 주세요."
    public static ResponseEntity<MessageResponse> answer(Duration wait, String what) {
        long seconds = wait.toSeconds() + (wait.toNanosPart() > 0 ? 1 : 0);
        seconds = Math.max(1, seconds);
        long minutes = (seconds + 59) / 60;
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds))
                .body(new MessageResponse(what + " " + minutes + "분 뒤에 다시 시도해 주세요."));
    }

}
