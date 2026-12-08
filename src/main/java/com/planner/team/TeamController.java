package com.planner.team;

import java.time.Clock;
import java.time.Duration;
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
import com.planner.common.AttemptLimiter;
import com.planner.common.Letters;
import com.planner.common.TooManyAttempts;
import com.planner.team.TeamResponses.CreateTeamRequest;
import com.planner.team.TeamResponses.JoinTeamRequest;
import com.planner.team.TeamResponses.LeaveTeamRequest;
import com.planner.team.TeamResponses.MyTeamResponse;
import com.planner.team.TeamResponses.TeamMonthResponse;

import jakarta.servlet.http.HttpServletRequest;

// 팀 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 어느 팀인지는 화면이 보낸 값이 아니라, 세션의 회원 번호로 매번 다시 찾는다.
// (나가기만은 화면이 보고 있던 팀 번호를 같이 받는다. 지금 팀과 같은지 확인하는 데만 쓰고, 다르면 409 로 막는다)
@RestController
@RequestMapping("/api/teams")
public class TeamController {

    // 틀린 초대 코드: 한 회원당 15분에 10번, 한 IP 당 15분에 50번 (학원처럼 여럿이 같은 IP 를 써도 오타로는 잘 닿지 않게 넉넉히)
    static final int CODE_TRIES_PER_USER = 10;
    static final int CODE_TRIES_PER_IP = 50;

    private final TeamService teamService;
    private final AttemptLimiter codeTriesByUser;
    private final AttemptLimiter codeTriesByIp;

    public TeamController(TeamService teamService, Clock clock) {
        this.teamService = teamService;
        this.codeTriesByUser = new AttemptLimiter(clock, CODE_TRIES_PER_USER, Duration.ofMinutes(15));
        this.codeTriesByIp = new AttemptLimiter(clock, CODE_TRIES_PER_IP, Duration.ofMinutes(15));
    }

    // 내 팀 (없으면 {"team":null})
    @GetMapping("/me")
    public MyTeamResponse myTeam(HttpServletRequest httpRequest) {
        return new MyTeamResponse(teamService.myTeam(LoginSession.getUserId(httpRequest)));
    }

    // 팀 만들기
    @PostMapping
    public ResponseEntity<?> create(@RequestBody CreateTeamRequest request, HttpServletRequest httpRequest) {
        // 보이지 않는 글자를 빼고 앞뒤 빈칸(전각 빈칸 포함)을 뗀 이름. 빈칸·보이지 않는 글자로만 된 이름은 받지 않는다 (독립 리뷰 E5)
        String name = request == null || request.name() == null ? "" : Letters.clean(request.name());
        // 글자 수는 사람이 보는 글자로 센다 (Letters 참고)
        if (name.isEmpty() || !Letters.hasVisible(name) || Letters.count(name) > 20) {
            return status(HttpStatus.BAD_REQUEST, "팀 이름은 1~20자로 입력해 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        if (teamService.isInTeam(userId)) {
            return status(HttpStatus.CONFLICT, TeamService.ALREADY_IN_TEAM);
        }
        try {
            teamService.create(userId, name);
        } catch (DataIntegrityViolationException e) {
            // 거의 같은 순간에 팀을 두 번 만들거나 다른 팀에 들어가려 한 경우 (한 사람 한 팀 약속에 걸림)
            return status(HttpStatus.CONFLICT, TeamService.ALREADY_IN_TEAM);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(new MyTeamResponse(teamService.myTeam(userId)));
    }

    // 초대 코드로 팀에 들어가기.
    // 틀린 코드는 한 회원당 15분에 10번, 한 IP 당 15분에 50번까지만 넣어 볼 수 있다. 넘으면 코드를 찾아보지 않고 429.
    // 코드는 6자리라서, 막지 않으면 끝없이 넣어 보다가 남의 팀에 들어가 팀원들의 일정을 볼 수 있다 (독립 리뷰 A9·D3)
    @PostMapping("/join")
    public ResponseEntity<?> join(@RequestBody JoinTeamRequest request, HttpServletRequest httpRequest) {
        if (request == null || request.inviteCode() == null || request.inviteCode().isBlank()) {
            return status(HttpStatus.BAD_REQUEST, "초대 코드를 입력해 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        String userKey = String.valueOf(userId);
        String ip = httpRequest.getRemoteAddr();
        // 코드를 찾기 전에 센다 (같은 순간에 많이 보내도 정한 횟수를 넘겨 찾아보지 못한다). IP 가 막혀 있으면 회원 쪽 센 것은 되돌린다
        Duration wait = codeTriesByUser.checkAndCount(userKey);
        if (wait == null) {
            wait = codeTriesByIp.checkAndCount(ip);
            if (wait != null) {
                codeTriesByUser.undo(userKey);
            }
        }
        if (wait != null) {
            return TooManyAttempts.answer(wait, "초대 코드를 너무 여러 번 틀렸습니다.");
        }
        try {
            teamService.join(userId, request.inviteCode());
        } catch (TeamRuleException e) {
            // 없는 코드(404)만 틀린 시도로 남긴다. 이미 팀에 있음(409)은 코드를 넣어 본 것이 아니므로 되돌린다
            if (e.getStatus() != HttpStatus.NOT_FOUND) {
                undoCodeTry(userKey, ip);
            }
            return status(e.getStatus(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            // 거의 같은 순간에 다른 팀에도 들어가려 한 경우 (한 사람 한 팀 약속에 걸림)
            undoCodeTry(userKey, ip);
            return status(HttpStatus.CONFLICT, TeamService.ALREADY_IN_TEAM);
        }
        // 맞는 코드였으므로 틀린 시도로 세지 않는다
        undoCodeTry(userKey, ip);
        return ResponseEntity.ok(new MyTeamResponse(teamService.myTeam(userId)));
    }

    private void undoCodeTry(String userKey, String ip) {
        codeTriesByUser.undo(userKey);
        codeTriesByIp.undo(ip);
    }

    // 팀에서 나가기. 화면이 보고 있던 팀 번호를 같이 보낸다. 예: {"teamId":3}
    @PostMapping("/leave")
    public ResponseEntity<?> leave(@RequestBody(required = false) LeaveTeamRequest request,
            HttpServletRequest httpRequest) {
        if (request == null || request.teamId() == null) {
            return status(HttpStatus.BAD_REQUEST, "나갈 팀을 알 수 없습니다. 새로고침한 뒤 다시 해 주세요.");
        }
        try {
            teamService.leave(LoginSession.getUserId(httpRequest), request.teamId());
        } catch (TeamRuleException e) {
            // 화면의 팀과 지금 팀이 다름(409)
            return status(e.getStatus(), e.getMessage());
        }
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
