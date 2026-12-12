// ====================================================================================
// 이 파일 한눈에 보기: LockConflictAdvice.java
// ====================================================================================
// [한마디로]
// 모든 컨트롤러에 공통으로 걸리는 오류 처리 하나예요. DB 의 잠금이 겹쳐서 요청 하나가 실패했을 때,
// "서버 고장(500)" 대신 409 와 "잠시 후 다시 해 주세요" 안내로 답해요.
// 식당으로 치면, 주방(서비스) 두 곳이 같은 장부 줄을 동시에 쓰려다 한쪽이 밀려났을 때
// 손님(브라우저)에게 "가게가 고장 났어요"가 아니라 "잠깐 겹쳤어요, 다시 주문해 주세요"라고
// 말해 주는 안내 담당이에요.
//
// [왜 필요한가요]
// 우리 서버는 같은 데이터를 두 요청이 동시에 바꾸지 못하게 DB 의 줄을 잠그고 읽어요.
// (예: UserRepository 의 findByIdForUpdate) 먼저 잠근 쪽이 끝날 때까지 다음 요청은 기다려요.
// 그런데 이 기다림이 실패로 끝나는 경우가 두 가지 있어요.
// - 두 요청이 같은 줄들을 서로 다른 순서로 잠그려다 둘 다 멈추는 경우예요. 이것을 교착이라고 해요.
//   이때 DB 가 한쪽을 실패시켜요. (MySQL 의 오류 번호 1213)
// - 잠금을 너무 오래 기다린 경우예요.
//   (MySQL 의 오류 번호 1205, 테스트용 H2 의 잠금 대기 시간 초과)
// 예전에는 이것이 그대로 500 "요청을 처리하지 못했습니다"가 되었어요 (독립 리뷰 B3).
// 하지만 데이터는 그대로이고 다시 하면 되는 일이에요. 그래서 409 와 "잠시 후 다시" 안내로 답해요.
// 잠금 순서를 맞춰서 이런 일이 생기지 않게 하는 것이 먼저이고, 이 파일은 마지막 안전장치예요.
//
// [앞뒤로 이어지는 파일]
// 컨트롤러 → 서비스 → 리포지토리(줄을 잠그고 읽는 메서드)에서 잠금 실패 예외가 나요.
// → 스프링이 그 예외를 이 파일의 lockFailed 메서드로 가져와요.
// → 이 파일은 MessageResponse(안내 문장 하나를 담는 상자)를 만들어서 돌려줘요.
//
// [이 파일에 나오는 낯선 말]
// - DB(데이터베이스): 데이터를 오래 보관하는 프로그램이에요. 서버를 껐다 켜도 내용이 남아요.
// - 잠금: DB 의 한 줄을 "내가 쓰는 중"이라고 표시해서, 다른 요청이 기다리게 하는 것이에요.
// - 교착: 두 요청이 서로 상대가 잠근 줄을 기다리느라 둘 다 멈춘 상태예요.
// - MySQL: 우리가 쓰는 DB 프로그램의 이름이에요.
// - H2: 테스트할 때만 잠깐 쓰는 가벼운 DB 예요. 테스트가 끝나면 사라져요.
// - 예외(exception): "문제가 생겼다"는 신호예요. `throw` 로 보내고 `try` ~ `catch` 로 받아요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 잘 됐는지 안 됐는지를 번호로 알려 줘요.
// - ResponseEntity: 상태 코드와 내용을 함께 담아 돌려주는 응답 상자예요.
// - 어노테이션: `@` 로 시작하는 이름표예요. 클래스나 메서드에 붙이면 스프링이 그것을 보고
//   알아서 처리해 줘요.
// - 로그(log): 서버가 일하면서 남기는 기록이에요.
// - JSON: 데이터를 글자로 적는 양식이에요. 이름과 값을 짝지어 적어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 config 폴더(패키지)에 있어요. 문지기와 공통 설정처럼,
// 여러 기능이 함께 쓰는 것을 모아 둔 폴더예요.
package com.planner.config;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Logger, LoggerFactory: 로그(서버가 남기는 기록)를 쓰는 도구와, 그 도구를 만들어 주는 곳
// - PessimisticLockingFailureException: "DB 잠금을 얻지 못했다"는 예외. 스프링이 만들어 둔 것
// - HttpStatus: 200, 400 같은 응답 번호에 이름을 붙여 둔 목록
// - ResponseEntity: 상태 코드와 내용을 함께 담아 돌려주는 응답 상자
// - ExceptionHandler: "이 예외는 이 메서드가 맡는다"는 이름표
// - RestControllerAdvice: "이 클래스는 모든 컨트롤러의 오류를 대신 처리한다"는 이름표
// - MessageResponse: 안내 문장 하나를 담는 우리 상자 (auth 폴더)
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.planner.auth.MessageResponse;

// 잠금 실패를 받아서 안내로 바꿔 주는 클래스예요. (자세한 까닭은 맨 위 [왜 필요한가요]에 있어요)
// @RestControllerAdvice: 스프링이 이 이름표를 보면 이 클래스의 객체를 하나 만들어 두어요.
//   그리고 어느 컨트롤러에서든 예외가 나면, 이 클래스에 그 예외를 맡는 메서드가 있는지 찾아봐요.
//   있으면 그 메서드가 돌려준 것을 JSON 으로 바꿔서 응답으로 내보내요.
//   그래서 컨트롤러마다 같은 try ~ catch 를 되풀이해서 쓰지 않아도 돼요.
@RestControllerAdvice
public class LockConflictAdvice {

    // 로그를 쓰는 도구예요. 서버를 돌리는 사람이 나중에 "무슨 일이 있었는지" 볼 수 있게 기록을 남겨요.
    // getLogger 에 이 클래스를 넘겨서, 기록에 "LockConflictAdvice 가 남긴 것"이라고 찍히게 해요.
    // (문법) private static final 은 "이 클래스 안에서만 쓰고, 하나만 만들어 두고, 바꾸지 않는다"예요.
    private static final Logger log = LoggerFactory.getLogger(LockConflictAdvice.class);

    // ------------------------------------------------------------------------------
    // lockFailed: 잠금이 겹쳐서 실패한 요청에 409 와 안내 문장으로 답하기
    // ------------------------------------------------------------------------------
    // [하는 일] 잠금 실패 예외를 받아서 기록을 남기고, 409 와 안내 문장을 돌려줘요.
    // [언제 불리나요] 요청을 처리하다가 PessimisticLockingFailureException 이 나면 스프링이 불러요.
    //   우리 코드가 직접 부르는 곳은 없어요.
    // [받는 것] e = 방금 난 잠금 실패 예외. 안에 DB 가 알려 준 까닭이 들어 있어요.
    // [돌려주는 것] 상태 코드 409 와 안내 문장이 담긴 응답 상자.
    //   화면에는 {"message":"다른 요청과 겹쳐서 ..."} 모양의 JSON 으로 나가요.
    // [예로 따라가 보기]
    //   두 요청이 서로 상대가 잠근 줄을 기다리다 DB 가 한쪽을 실패시켰다면
    //   1) 실패한 쪽 요청에서 잠금 실패 예외가 나요.
    //   2) 스프링이 그 예외를 이 메서드에 넘겨요.
    //   3) 로그에 까닭을 한 줄 남겨요.
    //   4) 409 와 "다른 요청과 겹쳐서 처리하지 못했습니다. 잠시 후 다시 해 주세요."가 돌아가요.
    // @ExceptionHandler(...): 괄호 안에 적은 종류의 예외가 나면 이 메서드가 맡는다는 이름표예요.
    // (문법) ResponseEntity<MessageResponse> 의 < > 는 상자에 무엇을 담는지 적는 표시예요.
    //   이것은 "MessageResponse 를 담은 응답 상자"예요.
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<MessageResponse> lockFailed(PessimisticLockingFailureException e) {
        // 1단계. 로그에 경고(warn) 한 줄을 남겨요. 사용자는 보지 못하고, 서버를 돌리는 사람만 봐요.
        // {} 자리에는 뒤에 적은 값이 들어가요. getMostSpecificCause().getMessage() 는
        // 겹겹이 싸인 예외 중 가장 안쪽 것, 곧 DB 가 직접 말한 까닭 문장을 꺼내요.
        log.warn("잠금이 겹쳐서 요청 하나를 처리하지 못했습니다: {}", e.getMostSpecificCause().getMessage());
        // 2단계. 응답을 만들어서 돌려줘요.
        // HttpStatus.CONFLICT 는 409(이미 있는 것과 부딪혀요)에 붙여 둔 이름이에요.
        // body(...) 에는 응답 내용을 넣어요. new MessageResponse(...) 로 안내 문장 상자를 새로 만들어요.
        // 500(서버 안에서 고장이 났어요)이 아니라 409 로 답하는 까닭은, 고장이 아니라
        // 잠깐 겹친 것이고 다시 하면 되는 일이기 때문이에요.
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new MessageResponse("다른 요청과 겹쳐서 처리하지 못했습니다. 잠시 후 다시 해 주세요."));
    }

}
