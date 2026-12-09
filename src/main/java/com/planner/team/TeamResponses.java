package com.planner.team;

import java.util.List;

import com.planner.calendar.CalendarResponses.DayLabelResponse;
import com.planner.calendar.CalendarResponses.TeamScheduleResponse;
import com.planner.label.LabelResponse;

// 팀 화면과 주고받는 값의 모양을 모아 둔 곳
public final class TeamResponses {

    private TeamResponses() {
    }

    // 내 팀. 팀이 없으면 team 이 null 이다
    public record MyTeamResponse(TeamResponse team) {
    }

    // 팀 하나와 팀원 목록
    public record TeamResponse(Long id, String name, String inviteCode, List<MemberResponse> members) {
    }

    // 팀원 한 명. 이메일은 보여 주지 않고 닉네임만
    public record MemberResponse(Long id, String nickname) {
    }

    // 팀 캘린더 한 달 치: 어느 팀인지(teamId, teamName)와 팀원마다 라벨, 날짜별 라벨, 일정
    public record TeamMonthResponse(String month, Long teamId, String teamName, List<MemberMonth> members) {
    }

    // 팀원 한 명의 한 달 치. 일정은 팀 캘린더용 모양이다 (알림 설정 없음, 남의 "나만 보기" 일정은 제목과 번호가 가려짐).
    // labels 는 그 사람이 가진 라벨 전부가 아니라 그달 dayLabels 에 쓰인 라벨만이다 (화면은 날짜 칸의 이름·색을 찾을 때만 쓴다)
    public record MemberMonth(Long userId, String nickname, List<LabelResponse> labels,
            List<DayLabelResponse> dayLabels, List<TeamScheduleResponse> schedules) {
    }

    // 팀을 만들 때 화면이 보내는 값
    public record CreateTeamRequest(String name) {
    }

    // 팀에 들어갈 때 화면이 보내는 값
    public record JoinTeamRequest(String inviteCode) {
    }

    // 팀에서 나갈 때 화면이 보내는 값: 화면이 보여 주고 있던 팀의 번호
    public record LeaveTeamRequest(Long teamId) {
    }

}
