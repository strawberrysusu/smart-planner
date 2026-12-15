// ====================================================================================
// 이 파일 한눈에 보기: TeamResponses.java
// ====================================================================================
// [한마디로]
// 팀 화면과 서버가 주고받는 값의 양식을 모아 둔 파일이에요.
// 식당으로 치면 주문서 양식(화면이 보내는 것)과 영수증 양식(서버가 돌려주는 것)을 한곳에 모아 둔 거예요.
//
// [왜 필요한가요]
// 양식이 정해져 있어야 화면과 서버가 서로 같은 칸 이름으로 값을 주고받을 수 있어요.
// 또 DB 카드(TeamMember 등)를 통째로 내보내지 않고, 필요한 칸만 골라 보낼 수 있어요.
//
// [사이트에서 언제 실행되나요]
// 팀 화면에서 팀을 만들 때, 들어갈 때, 나갈 때, 내 팀과 팀 캘린더를 볼 때마다 쓰여요.
// (화면 쪽은 frontend/src/TeamPage.tsx 에서 /api/teams 주소들을 불러요.)
//
// [앞뒤로 이어지는 파일]
// TeamController 가 요청을 받으면서 *Request 양식을 쓰고, TeamService 가 만든 값을
// 다른 양식에 담아 돌려줘요. 라벨과 일정 양식은 LabelResponse 와 CalendarResponses 에서 가져와요.
//
// [이 파일에 나오는 낯선 말]
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을 짝지어 적어요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - List<MemberResponse>: 꺾쇠 < > 는 상자에 무엇을 담는지 적는 표시예요. "팀원 양식들의 목록"이에요.
// ====================================================================================

// 이 파일은 com/planner/team 폴더(패키지)에 있어요.
package com.planner.team;

// [가져오기(import)]
// - List: 여러 개를 순서대로 담는 목록 (자바 기본 도구)
// - TeamScheduleResponse, LabelResponse: 다른 폴더에서 만든 양식을 가져와 써요.

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.planner.calendar.CalendarResponses.TeamScheduleResponse;
import com.planner.label.LabelResponse;

// 팀 화면과 주고받는 값의 모양을 모아 둔 곳
// final 은 "이 클래스를 물려받아 확장할 수 없다"는 표시예요. 양식 상자 역할만 해요.
public final class TeamResponses {

    // 생성자를 private 으로 막아서 이 클래스로 객체를 만들 수 없게 했어요. 안에 든 양식만 쓰라는 뜻이에요.
    private TeamResponses() {
    }

    // 내 팀. 팀이 없으면 team 이 null 이다
    // 화면에는 {"team":{...}} 또는 {"team":null} 모양의 JSON 글자로 가요.
    public record MyTeamResponse(TeamResponse team) {
    }

    // 팀 하나와 팀원 목록
    // id = 팀 번호, name = 팀 이름, inviteCode = 초대 코드, members = 팀원들
    public record TeamResponse(Long id, String name, String inviteCode, List<MemberResponse> members) {
    }

    // 팀원 한 명. 이메일은 보여 주지 않고 닉네임만
    // id 는 회원 번호예요.
    public record MemberResponse(Long id, String nickname) {
    }

    // month 는 "2026-12" 처럼 어느 달인지 적은 글자예요.
    // 팀 캘린더 한 달 치: 어느 팀인지(teamId, teamName)와 팀원마다 라벨, 날짜별 라벨, 일정
    public record TeamMonthResponse(String month, Long teamId, String teamName, List<MemberMonth> members) {
    }

    // 팀 달력은 나 자신을 포함해 날짜와 번호만 공유해요. 개인용 이름·색·버전은 넣지 않아요.
    // extraLabelIds = 대표 라벨과 함께 붙은 라벨 번호들 (없으면 빠진다)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TeamDayLabelResponse(String date, Long labelId, List<Long> extraLabelIds) {
    }

    // 팀원 한 명의 한 달 치. 일정은 팀 캘린더용 모양이다 (알림 설정 없음, 남의 "나만 보기" 일정은 제목과 번호가 가려짐).
    // labels 는 그 사람이 가진 라벨 전부가 아니라 그달 dayLabels 에 쓰인 라벨만이다 (화면은 날짜 칸의 이름·색을 찾을 때만 쓴다)
    public record MemberMonth(Long userId, String nickname, List<LabelResponse> labels,
            List<TeamDayLabelResponse> dayLabels, List<TeamScheduleResponse> schedules) {
    }

    // 팀을 만들 때 화면이 보내는 값 (주문서): 만들 팀의 이름
    public record CreateTeamRequest(String name) {
    }

    // 팀에 들어갈 때 화면이 보내는 값 (주문서): 친구에게 받은 초대 코드
    public record JoinTeamRequest(String inviteCode) {
    }

    // 팀에서 나갈 때 화면이 보내는 값: 화면이 보여 주고 있던 팀의 번호
    public record LeaveTeamRequest(Long teamId) {
    }

}
