package com.planner.team;

import java.util.List;

import com.planner.calendar.CalendarResponses.TeamScheduleResponse;
import com.planner.label.LabelResponse;

public final class TeamResponses {

    private TeamResponses() {
    }

    // team은 지금 보는 팀, teams는 들어가 있는 팀 전체다
    public record MyTeamResponse(TeamResponse team, List<TeamBrief> teams) {
    }

    public record TeamBrief(Long id, String name, int memberCount) {
    }

    public record TeamResponse(Long id, String name, String inviteCode, List<MemberResponse> members) {
    }

    public record MemberResponse(Long id, String nickname) {
    }

    public record TeamMonthResponse(String month, Long teamId, String teamName, List<MemberMonth> members) {
    }

    public record TeamDayLabelResponse(String date, Long labelId) {
    }

    public record MemberMonth(Long userId, String nickname, List<LabelResponse> labels,
            List<TeamDayLabelResponse> dayLabels, List<TeamScheduleResponse> schedules,
            List<TeamTaskListResponse> taskLists, List<TeamGoalResponse> goals) {
    }

    // 공유한 목록만 보낸다. 할 일 메모처럼 공유하지 않은 내용은 넣지 않는다.
    public record TeamTaskListResponse(String id, String title, String color, List<TeamTaskResponse> tasks) {
    }

    public record TeamTaskResponse(String title, boolean completed, String dueDate) {
    }

    public record TeamGoalResponse(Long id, String title, String targetDate, boolean done) {
    }

    public record CreateTeamRequest(String name, String requestId) {
    }

    public record JoinTeamRequest(String inviteCode) {
    }

    public record LeaveTeamRequest(Long teamId) {
    }

    public record RemoveMemberRequest(Long teamId, Long userId) {
    }

    public record RenewInviteCodeRequest(Long teamId) {
    }

}
