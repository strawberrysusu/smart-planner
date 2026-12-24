package com.planner.goal;

import java.util.List;

public final class GoalResponses {

    private GoalResponses() {
    }

    public record GoalResponse(Long id, String title, String targetDate, boolean done) {

        public static GoalResponse from(Goal goal) {
            return new GoalResponse(goal.getId(), goal.getTitle(),
                    goal.getTargetDate() == null ? null : goal.getTargetDate().toString(), goal.isDone());
        }
    }

    public record GoalListResponse(List<GoalResponse> goals, int limit, int titleMax, boolean shared,
            List<Long> teamIds) {
    }

    public record GoalRequest(String title, String targetDate, String requestId) {
    }

    public record DoneRequest(Boolean done) {
    }

    public record GoalShareRequest(Boolean shared, List<Long> teamIds) {
    }

}
