// ====================================================================================
// 이 파일 한눈에 보기: TooManyAttempts.java
// ====================================================================================
// [한마디로]
// "시도가 너무 많아요, 잠깐 뒤에 다시 해 주세요"라는 응답을 만들어 주는 도구예요.
// 식당으로 치면 같은 손님이 계속 문을 두드릴 때 "15분 뒤에 오세요"라고 적어 내미는 안내 쪽지예요.
//
// [왜 필요한가요]
// 비밀번호를 계속 바꿔 넣으며 맞혀 보는 시도를 막으려고 횟수를 세고, 넘으면 이 응답을 내보내요.
// 로그인, 비밀번호 바꾸기, 초대 코드 넣기가 같은 문장 규칙을 쓰려고 한곳에 모았어요.
//
// [사이트에서 언제 실행되나요]
// 로그인(AuthController), 비밀번호 확인(SettingsController), 팀 초대 코드 입력(TeamController)을
// 너무 여러 번 틀렸을 때 불려요.
//
// [앞뒤로 이어지는 파일]
// 위 세 컨트롤러 → 이 파일 → MessageResponse(auth 폴더, 안내 문장을 담는 양식)
// 몇 번까지 허용할지는 AttemptLimiter.java 가 세요.
//
// [이 파일에 나오는 낯선 말]
// - 429: "너무 자주 시도했어요"를 뜻하는 응답 번호예요.
// - 머리글(헤더): 응답의 본문과 별개로 앞에 붙는 안내 줄이에요. Retry-After 는 "몇 초 뒤에 다시 해도 돼요"예요.
// - ResponseEntity: 상태 코드와 내용을 함께 담아 돌려주는 응답 상자예요.
// - Duration: "3분", "15분" 같은 시간의 길이를 담는 자바 기본 도구예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.common 폴더(패키지)에 있어요.
package com.planner.common;

// [가져오기(import)]
// - Duration: 시간의 길이를 담는 자바 기본 도구
// - HttpHeaders: 응답 머리글의 이름들을 모아 둔 목록 (RETRY_AFTER 등)
// - HttpStatus: 응답 번호에 이름을 붙여 둔 목록
// - ResponseEntity: 상태 코드와 내용을 함께 담는 응답 상자
// - MessageResponse: {"message":"..."} 모양으로 안내 문장 하나를 담는 양식 (auth 폴더)
import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.planner.auth.MessageResponse;

// 429 (시도가 너무 많음) 답을 만든다. 로그인, 비밀번호 바꾸기, 초대 코드 넣기가 같이 쓴다.
// 몇 분 뒤에 다시 하면 되는지 문장으로 알려 주고, 같은 내용을 초 단위로 Retry-After 머리글에도 적는다
//
// (문법) final class 는 "이 클래스를 물려받아 확장할 수 없음"이에요.
public final class TooManyAttempts {

    // 생성자를 private 으로 막아서 이 클래스로 객체를 만들 수 없게 해요.
    // 아래 answer 는 static 이라 객체 없이 TooManyAttempts.answer(...) 로 바로 부르면 되기 때문이에요.
    private TooManyAttempts() {
    }

    // answer: 429 응답 만들기
    // [받는 것] wait = 앞으로 얼마나 기다려야 하는지, what = 앞 문장
    // [돌려주는 것] 429 번호, Retry-After 머리글, {"message":"..."} 가 담긴 응답 상자
    // what = 앞 문장. 예: "로그인 시도가 너무 많습니다." → "로그인 시도가 너무 많습니다. 15분 뒤에 다시 시도해 주세요."
    public static ResponseEntity<MessageResponse> answer(Duration wait, String what) {
        // 기다릴 시간을 초로 바꿔요. 1초에 못 미치는 나머지(나노초)가 조금이라도 있으면 1초를 더해 올림해요.
        // (문법) 조건 ? 값1 : 값2 는 "조건이 맞으면 값1, 아니면 값2"예요.
        long seconds = wait.toSeconds() + (wait.toNanosPart() > 0 ? 1 : 0);
        // 0초나 그보다 작은 값이 나와도 "0초 뒤에 다시 하세요"가 되지 않게 최소 1초로 맞춰요.
        seconds = Math.max(1, seconds);
        // 초를 분으로 올림해요. 59를 더한 뒤 60으로 나누면 1초만 남아도 1분으로 계산돼요.
        long minutes = (seconds + 59) / 60;
        // 429 번호를 정하고, Retry-After 머리글에 초 단위 숫자를 글자로 바꿔 적어요.
        // 마지막 줄에서 "앞 문장 + N분 뒤에 다시 시도해 주세요."를 안내 문장으로 담아 보내요.
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds))
                .body(new MessageResponse(what + " " + minutes + "분 뒤에 다시 시도해 주세요."));
    }

}
