// ====================================================================================
// 이 파일 한눈에 보기: InterviewResponses.java
// ====================================================================================
// [한마디로]
// 면접 연습 화면과 서버가 주고받는 값의 양식을 한곳에 모아 둔 파일이에요.
// 식당으로 치면 주문서 양식(QuestionRequest, AnswerRequest)과 영수증 양식(QuestionResponse,
// InterviewResponse)을 한 서랍에 모아 둔 거예요.
//
// [왜 필요한가요]
// 화면이 보내는 JSON 글자를 자바 객체로 바꾸고, 자바 객체를 JSON 으로 바꿔 내보내려면 칸 이름과
// 종류가 정해진 양식이 있어야 해요. DB 카드(InterviewQuestion)를 그대로 내보내지 않고
// 화면에 필요한 칸만 골라 담는 양식을 따로 둔 거예요.
//
// [사이트에서 언제 실행되나요]
// 면접 연습 화면이 질문 목록을 받거나, 질문과 답을 보낼 때마다 InterviewController 가 써요.
//
// [앞뒤로 이어지는 파일]
// InterviewController, InterviewService → 이 파일 ← InterviewQuestion(여기서 값을 꺼내 양식에 옮겨 담아요)
//
// [이 파일에 나오는 낯선 말]
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
// - JSON: 데이터를 글자로 적는 양식이에요. 칸 이름이 그대로 JSON 의 이름표가 돼요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// ====================================================================================

// 이 파일은 com.planner.interview 폴더(패키지)에 있어요. 면접 연습에 관한 코드를 모아 둔 곳이에요.
package com.planner.interview;

// List 는 여러 개를 줄 세워 담는 자바 기본 도구예요. 아래 InterviewResponse 의 질문 목록에 써요.
import java.util.List;

// 면접 연습 화면과 주고받는 값의 모양을 모아 둔 곳
//
// 이 클래스 자체는 양식들을 담는 서랍일 뿐이에요. 객체를 만들 일이 없어서
// 생성자를 private 으로 막아 두었어요(안은 비어 있어요).
public final class InterviewResponses {

    private InterviewResponses() {
    }

    // 질문 하나. answer = 적어 둔 답 (없으면 빈 글자), answerRevision = 답을 저장한 횟수 (저장할 때 다시 보낸다),
    // practiceCount = 연습한 횟수, lastPracticedOn = 마지막으로 연습한 날 "2026-12-09" (없으면 null)
    //
    // (문법) record QuestionResponse(Long id, String question, ...) 는 괄호 안의 칸들을 가진 상자를
    // 만들어요. 칸 이름이 JSON 이름표가 돼요. int 는 정수, String 은 글자예요.
    public record QuestionResponse(Long id, String question, String answer, int answerRevision, int practiceCount,
            String lastPracticedOn) {

        // DB 카드(InterviewQuestion) 한 장을 영수증 양식으로 옮겨 담아요. 객체 없이 부를 수 있어요(static).
        public static QuestionResponse from(InterviewQuestion q) {
            // 마지막 연습 날은 날짜 객체가 아니라 "2026-12-09" 같은 글자로 바꿔 담아요.
            // 연습한 적이 없으면 null 을 그대로 담아요. (문법) 조건 ? A : B 는 "조건이 맞으면 A, 아니면 B"예요.
            return new QuestionResponse(q.getId(), q.getQuestion(), q.getAnswer(), q.getAnswerRevision(),
                    q.getPracticeCount(), q.getLastPracticedOn() == null ? null : q.getLastPracticedOn().toString());
        }
    }

    // 면접 연습 화면이 받는 값 전부.
    // ready = 내 상황의 기본 질문을 이미 받았는지. false 면 화면이 POST /api/interview/start 로 받아 달라고 한다.
    // limit = 최대 질문 수, questionMax = 질문 최대 글자 수, answerMax = 답 최대 글자 수
    //
    // questions 는 위 QuestionResponse 의 목록이에요. List<...> 의 < > 는 상자에 무엇을 담는지 적는 표시예요.
    public record InterviewResponse(boolean ready, List<QuestionResponse> questions, int limit, int questionMax,
            int answerMax) {
    }

    // 질문을 더할 때 화면이 보내는 값. {"question":"..."} 로 와요
    public record QuestionRequest(String question) {
    }

    // 답을 저장할 때 화면이 보내는 값. revision = 화면이 답을 받을 때 같이 받은 answerRevision
    // revision 이 Integer 인 것은 "안 보냈음(null)"을 구별하려는 거예요. 컨트롤러가 null 이면 400 으로 막아요.
    public record AnswerRequest(String answer, Integer revision) {
    }

}
