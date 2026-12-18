package com.planner.interview;

import java.util.List;

public final class InterviewResponses {

    private InterviewResponses() {
    }

    public record QuestionResponse(Long id, String question, String answer, int answerRevision, int practiceCount,
            String lastPracticedOn) {

        public static QuestionResponse from(InterviewQuestion q) {
            return new QuestionResponse(q.getId(), q.getQuestion(), q.getAnswer(), q.getAnswerRevision(),
                    q.getPracticeCount(), q.getLastPracticedOn() == null ? null : q.getLastPracticedOn().toString());
        }
    }

    public record InterviewResponse(boolean ready, List<QuestionResponse> questions, int limit, int questionMax,
            int answerMax) {
    }

    public record QuestionRequest(String question, String requestId) {
    }

    public record AnswerRequest(String answer, Integer revision) {
    }

}
