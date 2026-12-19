package com.planner.team;

import java.util.List;

import com.planner.calendar.CalendarResponses.TeamScheduleResponse;
import com.planner.label.LabelResponse;

public final class TeamResponses {

    private TeamResponses() {
    }

    public record MyTeamResponse(TeamResponse team) {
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
            List<TeamDayLabelResponse> dayLabels, List<TeamScheduleResponse> schedules) {
    }

    public record CreateTeamRequest(String name) {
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
