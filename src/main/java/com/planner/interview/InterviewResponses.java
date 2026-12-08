package com.planner.interview;

import java.util.List;

// 면접 연습 화면과 주고받는 값의 모양을 모아 둔 곳
public final class InterviewResponses {

    private InterviewResponses() {
    }

    // 질문 하나. answer = 적어 둔 답 (없으면 빈 글자), answerRevision = 답을 저장한 횟수 (저장할 때 다시 보낸다),
    // practiceCount = 연습한 횟수, lastPracticedOn = 마지막으로 연습한 날 "2026-12-09" (없으면 null)
    public record QuestionResponse(Long id, String question, String answer, int answerRevision, int practiceCount,
            String lastPracticedOn) {

        public static QuestionResponse from(InterviewQuestion q) {
            return new QuestionResponse(q.getId(), q.getQuestion(), q.getAnswer(), q.getAnswerRevision(),
                    q.getPracticeCount(), q.getLastPracticedOn() == null ? null : q.getLastPracticedOn().toString());
        }
    }

    // 면접 연습 화면이 받는 값 전부.
    // ready = 내 상황의 기본 질문을 이미 받았는지. false 면 화면이 POST /api/interview/start 로 받아 달라고 한다.
    // limit = 최대 질문 수, questionMax = 질문 최대 글자 수, answerMax = 답 최대 글자 수
    public record InterviewResponse(boolean ready, List<QuestionResponse> questions, int limit, int questionMax,
            int answerMax) {
    }

    // 질문을 더할 때 화면이 보내는 값
    public record QuestionRequest(String question) {
    }

    // 답을 저장할 때 화면이 보내는 값. revision = 화면이 답을 받을 때 같이 받은 answerRevision
    public record AnswerRequest(String answer, Integer revision) {
    }

}
