package com.planner.calendar;

import org.springframework.http.HttpStatus;

// 일정 규칙에 어긋났을 때 CalendarService 가 던지는 예외.
// 예: 없는 일정(404), 다른 화면에서 이미 바뀐 일정(409), 이미 지난 알림 시각(400).
// 던지면 그때까지 한 저장이 모두 취소되고(@Transactional), CalendarController 가 잡아서 status 와 message 로 답한다.
// code 는 화면이 까닭을 알아보는 짧은 이름이다 (없으면 null)
public class CalendarRuleException extends RuntimeException {

    // 다른 화면(다른 탭, 다른 기기)에서 그사이 일정이 바뀌었다는 뜻의 이름. 화면은 이것을 받으면 이 달을 다시 받아 온다
    public static final String SCHEDULE_CHANGED = "SCHEDULE_CHANGED";

    // 다른 화면에서 그사이 그 날짜의 라벨이 바뀌었다는 뜻의 이름 (화면이 본 라벨과 지금 라벨이 다름). 화면은 이 달을 다시 받아 온다
    public static final String DAY_LABEL_CHANGED = "DAY_LABEL_CHANGED";

    private final HttpStatus status;
    private final String code;

    public CalendarRuleException(HttpStatus status, String message) {
        this(status, message, null);
    }

    public CalendarRuleException(HttpStatus status, String message, String code) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

}
