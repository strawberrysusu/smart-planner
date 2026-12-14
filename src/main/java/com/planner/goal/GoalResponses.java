// ====================================================================================
// 이 파일 한눈에 보기: GoalResponses.java
// ====================================================================================
// [한마디로]
// 목표 화면과 서버가 주고받는 "양식"을 모아 둔 파일이에요. 식당으로 치면 주문서 양식과
// 영수증 양식을 한 곳에 모아 둔 서류함이에요.
//
// [왜 필요한가요]
// 화면이 보내는 글자(JSON)를 자바 객체로 읽고, 서버가 돌려줄 값을 JSON 으로 적으려면
// "어떤 칸이 있는지" 양식이 정해져 있어야 해요. 이 파일이 그 양식이에요.
//
// [사이트에서 언제 실행되나요]
// 목표 화면을 열 때(목록 양식), 목표를 만들 때(GoalRequest), 다 했음을 바꿀 때(DoneRequest)
// 쓰여요. 바꾸는 요청이 성공해도 바뀐 뒤의 목록 양식(GoalListResponse)을 돌려줘요.
//
// [앞뒤로 이어지는 파일]
// 화면(GoalsPage.tsx) ↔ GoalController 가 이 양식으로 값을 받고 돌려줘요.
// GoalService 가 GoalListResponse 를 만들어 돌려주고, GoalResponse.from 이 Goal 카드를 바꿔요.
//
// [이 파일에 나오는 낯선 말]
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을 짝지어 적어요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - 클래스 안의 클래스: 한 파일 안에 작은 클래스를 여러 개 넣어 둔 모양이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.goal 폴더(패키지)에 있어요. 목표(goal)에 관한 파일만 모아 둔 곳이에요.
package com.planner.goal;

// List: 여러 개를 줄 세워 담는 목록이에요 (자바 기본 도구).
import java.util.List;

// 목표 화면과 주고받는 값의 모양을 모아 둔 곳
// (문법) final class 는 "이 클래스를 물려받아 확장할 수 없다"예요. 아래 private 생성자는
// 비어 있어서, 이 클래스로는 객체를 만들 수 없어요. 양식을 담는 상자 역할만 해요.
public final class GoalResponses {

    private GoalResponses() {
    }

    // 목표 하나. targetDate = "2027-03-31" (없으면 null), done = 다 했는지
    // 화면에 보낼 때는 JSON 글자 {"id":3,"title":"토익 900점",...} 모양이 돼요.
    public record GoalResponse(Long id, String title, String targetDate, boolean done) {

        // Goal 카드(DB 의 한 줄)를 화면에 보낼 양식으로 바꿔요.
        // 날짜가 비어 있으면 null 을 그대로 두고, 있으면 toString() 으로 "2027-03-31" 같은
        // 글자로 바꿔요. 다 했는지는 Goal 의 isDone 이 알려 줘요.
        // (문법) 조건 ? A : B 는 "조건이 맞으면 A, 아니면 B"예요.
        public static GoalResponse from(Goal goal) {
            return new GoalResponse(goal.getId(), goal.getTitle(),
                    goal.getTargetDate() == null ? null : goal.getTargetDate().toString(), goal.isDone());
        }
    }

    // 목표 화면이 받는 값 전부: 내 목표들(만든 순서), 최대 개수, 이름 최대 글자 수
    // 한도(limit 와 titleMax)를 같이 보내서 화면이 "20개까지" 같은 안내를 서버 값과 맞춰요.
    public record GoalListResponse(List<GoalResponse> goals, int limit, int titleMax) {
    }

    // 목표를 만들 때 화면이 보내는 값. targetDate 는 비워도 된다 (null 또는 빈 글자 = 날짜 없음)
    // 주문서 양식이에요. 날짜가 글자(String)인 까닭은 화면이 "2027-03-31" 글자로 보내기 때문이고,
    // 이 글자를 날짜로 바꾸는 일은 GoalController 가 해요.
    public record GoalRequest(String title, String targetDate) {
    }

    // 다 했는지 바꿀 때 화면이 보내는 값
    // Boolean(대문자 B)은 true, false 말고 null(비어 있음)도 담을 수 있는 종류예요.
    // 화면이 done 을 빼먹은 요청을 컨트롤러가 알아채고 걸러 내려고 이 종류를 써요.
    public record DoneRequest(Boolean done) {
    }

}
