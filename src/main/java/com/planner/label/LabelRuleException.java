// ====================================================================================
// 이 파일 한눈에 보기: LabelRuleException.java
// ====================================================================================
// [한마디로]
// 라벨 규칙에 어긋났을 때 LabelService 가 보내는 "문제가 생겼다"는 신호(예외)예요.
// 식당으로 치면, 주방(서비스)이 "이 주문은 규칙 때문에 못 만들어요"라고 적어서 주문 받는
// 직원(컨트롤러)에게 돌려보내는 쪽지예요. 쪽지에는 까닭과 손님에게 할 말이 적혀 있어요.
//
// [왜 필요한가요]
// 라벨에는 규칙이 있어요. 한 회원이 만들 수 있는 개수가 정해져 있고, 같은 이름을 두 번 쓸 수
// 없고, 없는 라벨이나 남의 라벨은 고칠 수 없어요. 규칙에 걸리면 하던 일을 멈추고, 손님에게
// "왜 안 됐는지"를 알려 줘야 해요. 이 예외가 없으면 주방이 "어떤 응답 번호로, 어떤 문장으로
// 답해야 하는지"를 직원에게 전할 방법이 없어요.
//
// [사이트에서 언제 실행되나요]
// 화면 코드 LabelSettings.tsx (설정의 라벨 관리)에서 라벨을 만들거나, 이름과 색을 바꾸거나,
// 순서를 바꾸거나, 지울 때 규칙에 걸리면 만들어져요. 화면은 답에 실린 code 가
// "LABEL_CHANGED" 인지, "LABEL_DAYS_CHANGED" 인지를 보고 다르게 움직여요.
//
// [앞뒤로 이어지는 파일]
// - 던지는 곳: LabelService (create, update, delete, reorder 와 그 안에서 쓰는 작은 메서드들)
// - 받는 곳: LabelController. catch 로 잡아서 status(응답 번호)와 message(안내 문장)로 답해요.
//   code 가 있으면 LabelSettingResponses 의 LabelConflictResponse 에 담아 code, dayCount 도 보내요.
// - 비슷한 파일: common 폴더의 RuleException. 추천, 면접 연습, 목표가 같은 일에 쓰는 예외예요.
//   라벨은 예전부터 이 파일을 따로 써요.
//
// [이 파일에 나오는 낯선 말]
// - 예외(exception): "문제가 생겼다"는 신호예요. `throw` 로 보내고 `try` ~ `catch` 로 받아요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 잘 됐는지 안 됐는지를 번호로 알려 줘요.
//   - 404 그런 것이 없어요 / 409 이미 있는 것과 부딪혀요
// - 트랜잭션(`@Transactional`): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면
//   전부 없던 일이 돼요.
// - 필드: 객체가 가진 칸(데이터)이에요. 메서드: 객체가 할 수 있는 일이에요.
// - 생성자: 객체를 만들 때 한 번 실행되는 코드예요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - `final`: 한 번 정하면 바꿀 수 없다는 표시예요.
// - `private` / `public`: 이 클래스 안에서만 쓸 수 있음 / 어디서나 쓸 수 있음.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/label 폴더에 들어 있어요.
// label 폴더는 라벨(날짜에 붙이는 색 이름표)에 관한 코드를 모아 둔 곳이에요.
package com.planner.label;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄이에요.
// - HttpStatus: 404, 409 같은 응답 번호에 이름을 붙여 둔 목록 (스프링이 줘요)
import org.springframework.http.HttpStatus;

import com.planner.common.RuleException;

public class LabelRuleException extends RuleException {

    // dayCount: 지우기를 막았을 때의 "지금 붙은 날짜 수"예요. 없으면 null 이에요.
    // 예: 화면은 "날짜 8개에서도 빠져요"라고 보여 줬는데 그사이 10개가 됐다면 여기에 10 이 들어가요.
    // 화면은 이 숫자를 받아서 새 숫자로 다시 물어봐요.
    private final Long dayCount;

    // ------------------------------------------------------------------------------
    // 생성자 1: 응답 번호와 안내 문장만 받는 짧은 모양
    // ------------------------------------------------------------------------------
    // [하는 일] code 와 dayCount 가 필요 없는 흔한 경우에 써요. 두 칸은 null 로 채워요.
    // [누가 부르나요] LabelService 가 불러요. 예를 들면
    //   new LabelRuleException(HttpStatus.NOT_FOUND, "라벨을 찾을 수 없습니다.")
    // [받는 것] status = 응답 번호, message = 손님에게 보여 줄 안내 문장
    public LabelRuleException(HttpStatus status, String message) {
        // (문법) this(...) 는 "이 클래스의 다른 생성자를 불러라"예요. 아래의 칸 네 개짜리
        // 생성자에 일을 넘기면서, code 와 dayCount 자리에 null(비어 있음)을 넣어요.
        // 같은 코드를 두 번 쓰지 않으려고 이렇게 해요.
        this(status, message, null, null);
    }

    // ------------------------------------------------------------------------------
    // 생성자 2: 네 가지를 모두 받는 모양
    // ------------------------------------------------------------------------------
    // [하는 일] 받은 값을 이 예외의 칸에 넣어요.
    // [누가 부르나요] 위의 짧은 생성자, 그리고 LabelService 의 update 와 delete 가 불러요.
    //   update 는 code 에 "LABEL_CHANGED" 를 넣고 dayCount 는 null 로 둬요.
    //   delete 는 code 에 "LABEL_DAYS_CHANGED" 를, dayCount 에 지금 붙은 날짜 수를 넣어요.
    // [받는 것] status = 응답 번호, message = 안내 문장,
    //   code = 까닭을 알리는 짧은 이름(없으면 null), dayCount = 지금 붙은 날짜 수(없으면 null)
    public LabelRuleException(HttpStatus status, String message, String code, Long dayCount) {
        super(status, message, code);
        this.dayCount = dayCount;
    }

    // ------------------------------------------------------------------------------
    // getDayCount: 지금 붙은 날짜 수 꺼내기
    // ------------------------------------------------------------------------------
    // [하는 일] dayCount 칸의 값을 돌려줘요. 지우기를 막은 경우가 아니면 null 이 나와요.
    // [언제 불리나요] LabelController 의 ruleBroken 이 code 가 있는 답을 만들 때 불러요.
    public Long getDayCount() {
        return dayCount;
    }
}
