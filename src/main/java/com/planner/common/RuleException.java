// ====================================================================================
// 이 파일 한눈에 보기: RuleException.java
// ====================================================================================
// [한마디로]
// "규칙에 어긋났어요"를 알리는 신호(예외)예요. 어떤 응답 번호와 어떤 안내 문장으로 답할지를 함께 실어 날라요.
// 식당으로 치면 주방이 직원에게 "이 주문은 안 돼요, 이유는 이거예요"라고 적어 넘기는 쪽지예요.
//
// [왜 필요한가요]
// 서비스(주방)는 손님에게 직접 답하지 못해요. 문제가 생기면 이 신호를 보내고, 컨트롤러(직원)가 받아서
// 번호(status)와 문장(message)을 그대로 응답에 담아 줘요.
//
// [사이트에서 언제 실행되나요]
// 개수 초과, 같은 이름, 남의 번호나 없는 번호 등을 보냈을 때예요.
// (GoalService, RecommendService, InterviewService 가 던지고, 각 컨트롤러가 받아요.)
//
// [이 파일에 나오는 낯선 말]
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 400 은 보낸 내용이 잘못됐다, 404 는 그런 것이 없다,
//   409 는 이미 있는 것과 부딪힌다는 뜻이에요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부 없던 일이 돼요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.common 폴더(패키지)에 있어요.
package com.planner.common;

// HttpStatus: 200, 404 같은 응답 번호에 이름을 붙여 둔 목록이에요. (HttpStatus.CONFLICT 는 409)
import org.springframework.http.HttpStatus;

// 규칙에 어긋났을 때(개수 초과, 같은 이름, 남의 번호나 없는 번호 등) 추천·면접 연습·목표 서비스가 던지는 예외.
// 던지면 그때까지 한 저장이 모두 취소되고(@Transactional), 컨트롤러가 잡아서 status 와 message 로 답한다.
// (라벨과 팀은 예전부터 같은 일을 하는 LabelRuleException, TeamRuleException 을 따로 쓴다)
//
// (문법) extends RuntimeException 은 "이 클래스는 예외의 한 종류"라는 뜻이에요.
// RuntimeException 은 메서드마다 미리 선언하지 않아도 던질 수 있는 가벼운 예외예요.
public class RuleException extends RuntimeException {

    // 응답에 쓸 번호예요. 예: HttpStatus.CONFLICT(409). final 이라 만든 뒤에는 바꿀 수 없어요.
    private final HttpStatus status;
    private final String code;

    public RuleException(HttpStatus status, String message) {
        this(status, message, null);
    }

    protected RuleException(HttpStatus status, String message, String code) {
        super(message);
        this.status = status;
        this.code = code;
    }

    // 컨트롤러가 catch 에서 번호를 꺼낼 때 써요. (GoalController 에서 e.getStatus() 로 부르는 것을 확인했어요)
    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
