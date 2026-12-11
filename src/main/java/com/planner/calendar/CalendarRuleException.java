// ====================================================================================
// 이 파일 한눈에 보기: CalendarRuleException.java
// ====================================================================================
// [한마디로]
// 일정이나 날짜 라벨이 규칙에 어긋났을 때 "문제가 생겼다"고 알리는 신호(예외)예요.
// 주방(CalendarService)이 "이건 못 해요"라고 쪽지를 던지면, 주문 받는 직원(CalendarController)이
// 그 쪽지를 받아서 손님에게 이유를 전해요.
//
// [왜 필요한가요]
// 주방이 직접 손님에게 답할 수는 없어요. 그래서 "상태 코드 + 안내 문장 + 짧은 이름"을 이 쪽지에
// 담아 던지고, 직원이 받아서 응답으로 바꿔요. 이게 없으면 규칙에 걸려도 그냥 500(서버 고장)이 나가요.
//
// [사이트에서 언제 실행되나요]
// 일정을 만들거나 고치거나 지울 때, 날짜에 라벨을 붙이거나 뗄 때 규칙에 걸리면 만들어져요.
// 예: 없는 일정(404), 다른 화면에서 이미 바뀐 일정(409), 이미 지난 알림 시각(400).
//
// [앞뒤로 이어지는 파일]
// CalendarService 가 던짐 → 이 파일 → CalendarController 의 ruleBroken 메서드가 받아서 응답으로 바꿈
//
// [이 파일에 나오는 낯선 말]
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부
//   없던 일이 돼요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. (400 보낸 내용이 잘못됐어요 / 404 그런 것이
//   없어요 / 409 이미 있는 것과 부딪혀요)
// - final: 한 번 정하면 바꿀 수 없다는 표시예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 calendar 폴더(패키지)에 있어요. 캘린더(날짜 라벨과 일정)에 관한 코드를 모아 둔 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// - HttpStatus: 200, 400 같은 응답 번호에 이름을 붙여 둔 목록 (예: HttpStatus.CONFLICT 는 409)
import org.springframework.http.HttpStatus;

// 일정 규칙에 어긋났을 때 CalendarService 가 던지는 예외예요.
// 예: 없는 일정(404), 다른 화면에서 이미 바뀐 일정(409), 이미 지난 알림 시각(400).
// 던지면 그때까지 한 저장이 모두 취소되고(@Transactional), CalendarController 가 잡아서
// status 와 message 로 답해요.
// code 는 화면이 까닭을 알아보는 짧은 이름이에요 (없으면 null).
//
// (문법) extends RuntimeException 은 "이 클래스는 자바의 기본 예외 종류를 물려받는다"는 뜻이에요.
// 그래서 throw 로 던질 수 있어요.
public class CalendarRuleException extends RuntimeException {

    // 다른 화면(다른 탭, 다른 기기)에서 그사이 일정이 바뀌었다는 뜻의 이름이에요.
    // 화면은 이것을 받으면 이 달을 다시 받아 와요.
    // (문법) static final 은 "객체마다 따로 갖지 않고 하나만 두며, 바꿀 수 없는 값"이에요.
    public static final String SCHEDULE_CHANGED = "SCHEDULE_CHANGED";

    // 다른 화면에서 그사이 그 날짜의 라벨이 바뀌었다는 뜻의 이름이에요.
    // (화면이 본 라벨과 지금 라벨이 다를 때예요.) 화면은 이 달을 다시 받아 와요.
    public static final String DAY_LABEL_CHANGED = "DAY_LABEL_CHANGED";

    // 응답에 붙일 상태 코드예요. 예: 404, 409, 400
    private final HttpStatus status;
    // 화면이 까닭을 알아보는 짧은 이름이에요. 위의 두 상수 중 하나이거나, 없으면 null 이에요.
    private final String code;

    // code 가 필요 없을 때 쓰는 생성자예요. 아래 생성자를 code 에 null 을 넣어서 불러요.
    // (문법) this(...) 는 같은 클래스의 다른 생성자를 부르는 거예요.
    public CalendarRuleException(HttpStatus status, String message) {
        this(status, message, null);
    }

    // CalendarService 가 예외를 만들 때 불러요. 안내 문장은 부모 클래스(RuntimeException)에 넘겨서
    // getMessage() 로 꺼낼 수 있게 하고, 상태 코드와 이름은 위의 칸에 넣어 둬요.
    public CalendarRuleException(HttpStatus status, String message, String code) {
        super(message);
        this.status = status;
        this.code = code;
    }

    // 컨트롤러가 응답의 상태 코드를 정할 때 꺼내 가요.
    public HttpStatus getStatus() {
        return status;
    }

    // 컨트롤러가 "code 가 있는 답"을 만들지 정할 때 꺼내 가요. 없으면 null 이에요.
    public String getCode() {
        return code;
    }

}
