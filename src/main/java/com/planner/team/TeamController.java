package com.planner.team;

import java.time.YearMonth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.DateTexts;
import com.planner.team.TeamResponses.CreateTeamRequest;
import com.planner.team.TeamResponses.JoinTeamRequest;
import com.planner.team.TeamResponses.MyTeamResponse;
import com.planner.team.TeamResponses.TeamMonthResponse;

import jakarta.servlet.http.HttpServletRequest;

// 팀 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 어느 팀인지는 화면이 보낸 값이 아니라, 세션의 회원 번호로 매번 다시 찾는다
@RestController
@RequestMapping("/api/teams")
public class TeamController {

    private final TeamService teamService;

    public TeamController(TeamService teamService) {
        this.teamService = teamService;
    }

    // 내 팀 (없으면 {"team":null})
    @GetMapping("/me")
    public MyTeamResponse myTeam(HttpServletRequest httpRequest) {
        return new MyTeamResponse(teamService.myTeam(LoginSession.getUserId(httpRequest)));
    }

    // 팀 만들기
    @PostMapping
    public ResponseEntity<?> create(@RequestBody CreateTeamRequest request, HttpServletRequest httpRequest) {
        String name = request == null || request.name() == null ? "" : request.name().trim();
        if (name.isEmpty() || name.length() > 20) {
            return status(HttpStatus.BAD_REQUEST, "팀 이름은 1~20자로 입력해 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        if (teamService.isInTeam(userId)) {
            return status(HttpStatus.CONFLICT, "이미 팀에 들어가 있습니다. 지금은 팀 하나에만 들어갈 수 있습니다.");
        }
        try {
            teamService.create(userId, name);
        } catch (DataIntegrityViolationException e) {
            // 거의 같은 순간에 팀을 두 번 만들려 한 경우
            return status(HttpStatus.CONFLICT, "이미 팀에 들어가 있습니다. 지금은 팀 하나에만 들어갈 수 있습니다.");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(new MyTeamResponse(teamService.myTeam(userId)));
    }

    // 초대 코드로 팀에 들어가기
    @PostMapping("/join")
    public ResponseEntity<?> join(@RequestBody JoinTeamRequest request, HttpServletRequest httpRequest) {
        if (request == null || request.inviteCode() == null || request.inviteCode().isBlank()) {
            return status(HttpStatus.BAD_REQUEST, "초대 코드를 입력해 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        if (teamService.isInTeam(userId)) {
            return status(HttpStatus.CONFLICT, "이미 팀에 들어가 있습니다. 지금은 팀 하나에만 들어갈 수 있습니다.");
        }
        Team team = teamService.findByCode(request.inviteCode());
        if (team == null) {
            return status(HttpStatus.NOT_FOUND, "초대 코드를 찾을 수 없습니다.");
        }
        try {
            teamService.join(userId, team);
        } catch (DataIntegrityViolationException e) {
            return status(HttpStatus.CONFLICT, "이미 팀에 들어가 있습니다. 지금은 팀 하나에만 들어갈 수 있습니다.");
        }
        return ResponseEntity.ok(new MyTeamResponse(teamService.myTeam(userId)));
    }

    // 팀에서 나가기
    @PostMapping("/leave")
    public ResponseEntity<Void> leave(HttpServletRequest httpRequest) {
        teamService.leave(LoginSession.getUserId(httpRequest));
        return ResponseEntity.noContent().build();
    }

    // 팀 캘린더 한 달 치. 예: GET /api/teams/calendar?month=2026-12
    @GetMapping("/calendar")
    public ResponseEntity<?> calendar(@RequestParam(required = false) String month, HttpServletRequest httpRequest) {
        YearMonth yearMonth = DateTexts.parseMonth(month);
        if (yearMonth == null) {
            return status(HttpStatus.BAD_REQUEST, "month 는 2026-12 같은 모양이어야 합니다.");
        }
        TeamMonthResponse response = teamService.teamMonth(LoginSession.getUserId(httpRequest), yearMonth);
        if (response == null) {
            return status(HttpStatus.NOT_FOUND, "아직 팀이 없습니다.");
        }
        return ResponseEntity.ok(response);
    }

    private ResponseEntity<MessageResponse> status(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new MessageResponse(message));
    }

}
