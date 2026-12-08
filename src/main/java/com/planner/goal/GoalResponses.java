package com.planner.goal;

import java.util.List;

// 목표 화면과 주고받는 값의 모양을 모아 둔 곳
public final class GoalResponses {

    private GoalResponses() {
    }

    // 목표 하나. targetDate = "2027-03-31" (없으면 null), done = 다 했는지
    public record GoalResponse(Long id, String title, String targetDate, boolean done) {

        public static GoalResponse from(Goal goal) {
            return new GoalResponse(goal.getId(), goal.getTitle(),
                    goal.getTargetDate() == null ? null : goal.getTargetDate().toString(), goal.isDone());
        }
    }

    // 목표 화면이 받는 값 전부: 내 목표들(만든 순서), 최대 개수, 이름 최대 글자 수
    public record GoalListResponse(List<GoalResponse> goals, int limit, int titleMax) {
    }

    // 목표를 만들 때 화면이 보내는 값. targetDate 는 비워도 된다 (null 또는 빈 글자 = 날짜 없음)
    public record GoalRequest(String title, String targetDate) {
    }

    // 다 했는지 바꿀 때 화면이 보내는 값
    public record DoneRequest(Boolean done) {
    }

}
