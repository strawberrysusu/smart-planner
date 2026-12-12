// ====================================================================================
// 이 파일 한눈에 보기: TeamRuleException.java
// ====================================================================================
// [한마디로]
// "팀 규칙을 어겼어요"라는 신호(예외)를 만드는 클래스예요. 신호에는 응답 번호와 알려 줄 문장이 붙어요.
// 식당으로 치면, 주방이 "이 주문은 규칙상 안 돼요"라고 쓴 쪽지를 주문 받는 직원에게 넘기는 거예요.
//
// [왜 필요한가요]
// 주방(TeamService)은 어떤 문제인지 알지만 손님에게 직접 답하지 않아요. 이 쪽지가 있어야
// 직원(TeamController)이 문제에 맞는 번호와 문장으로 답할 수 있어요.
//
// [사이트에서 언제 실행되나요]
// 없는 초대 코드를 넣었을 때, 이미 팀에 있는데 또 들어가려 할 때, 화면이 보던 팀과 지금 팀이 다를 때예요.
//
// [앞뒤로 이어지는 파일]
// TeamService 가 던져요(throw) → TeamController 가 잡아서(catch) 응답으로 바꿔요.
//
// [이 파일에 나오는 낯선 말]
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 404 는 "그런 것이 없어요", 409 는
//   "이미 있는 것과 부딪혀요"예요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부 없던 일이 돼요.
// ====================================================================================

// 이 파일은 com/planner/team 폴더(패키지)에 있어요.
package com.planner.team;

// [가져오기(import)]
// - HttpStatus: 200, 404, 409 같은 응답 번호에 이름을 붙여 둔 목록 (스프링 제공)

import org.springframework.http.HttpStatus;

// 팀 규칙에 어긋났을 때(없는 초대 코드, 이미 팀에 있음, 화면이 보던 팀과 지금 팀이 다름) TeamService 가 던지는 예외.
// 던지면 그때까지 한 저장이 모두 취소되고(@Transactional), TeamController 가 잡아서 status 와 message 로 답한다
// extends RuntimeException: 자바의 기본 예외를 물려받는다는 뜻이에요. 그래서 throw 로 던질 수 있어요.
public class TeamRuleException extends RuntimeException {

    // 손님에게 돌려줄 응답 번호예요. (예: 404, 409) final 이라 한 번 정하면 바꿀 수 없어요.
    private final HttpStatus status;

    // 번호와 문장을 받아서 예외를 만들어요. 주로 TeamService 가 부르고, 문장은 화면에 보여 줄 안내문이에요.
    public TeamRuleException(HttpStatus status, String message) {
        // 문장은 부모 클래스(RuntimeException)가 보관해요. 나중에 getMessage() 로 꺼낼 수 있어요.
        super(message);
        this.status = status;
    }

    // 보관해 둔 응답 번호를 꺼내 줘요. TeamController 가 응답을 만들 때 써요.
    public HttpStatus getStatus() {
        return status;
    }

}
