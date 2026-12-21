// ====================================================================================
// 이 파일 한눈에 보기: LabelSettingResponses.java
// ====================================================================================
// [한마디로]
// 설정의 "라벨 관리"에서 화면과 서버가 주고받는 값의 양식을 한곳에 모아 둔 파일이에요.
// 식당으로 치면 주문서 양식(LabelRequest, LabelOrderRequest)과 영수증 양식(나머지)을 모아 둔 서랍이에요.
//
// [왜 필요한가요]
// 화면이 보내는 글자(JSON)를 자바가 읽으려면 "어떤 칸이 있는지" 정해 둔 양식이 필요해요.
// 돌려줄 때도 같아요. 양식이 없으면 컨트롤러가 값을 꺼내거나 담을 방법이 없어요.
//
// [사이트에서 언제 실행되나요]
// 설정의 "라벨 관리"에서 만들기, 고치기, 순서 바꾸기, 지우기를 할 때마다 쓰여요.
//
// [앞뒤로 이어지는 파일]
// 화면(LabelSettings.tsx) → LabelController 가 이 양식으로 요청을 읽고 답을 만들어요.
// LabelService 의 list 가 LabelSetting 을 만들어 줘요.
//
// [이 파일에 나오는 낯선 말]
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을 짝지어 적어요.
// - 요청(request) / 응답(response): 브라우저가 서버에 보내는 "이거 해 주세요" / 서버가 돌려주는 답이에요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 이 파일에는 409(이미 있는 것과 부딪혀요)가 나와요.
// - List<Long> 의 < > 는 상자에 무엇을 담는지 적는 표시예요. 이것은 "번호들의 목록"이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/label 폴더(패키지)에 있어요. 라벨에 관한 코드를 모아 둔 곳이에요.
package com.planner.label;

// [가져오기(import)]
// - List: 목록이라는 약속 (자바 기본 도구)
import java.util.List;

// 설정 화면의 "라벨 관리"와 주고받는 값의 모양을 모아 둔 곳
//
// (문법) public final class 는 "어디서나 쓸 수 있고, 이 클래스를 물려받을 수 없음"이에요.
// 이 클래스 자체는 객체를 만들 일이 없고, 안에 든 양식(record)들을 담는 서랍 역할만 해요.
// 그래서 쓰는 쪽은 LabelSettingResponses.LabelSetting 처럼 서랍 이름을 앞에 붙여 불러요.
public final class LabelSettingResponses {

    // 생성자를 private(이 클래스 안에서만 쓸 수 있음)로 막아서, 밖에서 new 로 이 서랍을 만들지 못하게 해요.
    // 안은 비어 있어요.
    private LabelSettingResponses() {
    }

    public record LabelSetting(Long id, String name, String color, long dayCount, long scheduleCount, int spoonReward,
            int spoonMin, int spoonMax) {
    }

    // id -1인 '기타'는 저장된 라벨이 아니라 따로 보낸다.
    public record LabelListResponse(List<LabelSetting> labels, LabelSetting other, int limit) {
    }

    public record LabelRequest(String name, String color, String previousName, String previousColor, String requestId) {
    }

    public record LabelSpoonRequest(Integer reward) {
    }

    // 순서를 바꿀 때 화면이 보내는 값: 내 라벨 번호를 원하는 순서대로 전부(ids)와, 화면이 보던 순서(previousIds)
    // 예: ids = [3,1,2], previousIds = [1,2,3] 은 "1,2,3 순서로 보던 것을 3,1,2 로 바꿔 주세요"예요.
    public record LabelOrderRequest(List<Long> ids, List<Long> previousIds) {
    }

    // 라벨 규칙에 걸렸을 때의 답에 까닭 이름(code)과 지금 붙은 날짜 수(dayCount, 지우기를 막았을 때만)를 같이 보낸다
    // message 는 사람이 읽는 안내 문장이고, code 는 화면 코드가 까닭을 알아보는 짧은 이름이에요.
    public record LabelConflictResponse(String message, String code, Long dayCount) {
    }

}
