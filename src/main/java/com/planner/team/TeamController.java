package com.planner.team;

import java.time.Clock;
import java.time.Duration;
import java.time.YearMonth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.DateTexts;
import com.planner.common.AttemptLimiter;
import com.planner.common.CreationRequests;
import com.planner.common.Letters;
import com.planner.common.TooManyAttempts;
import com.planner.team.TeamResponses.CreateTeamRequest;
import com.planner.team.TeamResponses.JoinTeamRequest;
import com.planner.team.TeamResponses.LeaveTeamRequest;
import com.planner.team.TeamResponses.MyTeamResponse;
import com.planner.team.TeamResponses.RemoveMemberRequest;
import com.planner.team.TeamResponses.RenewInviteCodeRequest;
import com.planner.team.TeamResponses.TeamMonthResponse;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/teams")
public class TeamController {

    static final int CODE_TRIES_PER_USER = 10;
    static final int CODE_TRIES_PER_IP = 50;

    private final TeamService teamService;
    private final CreationRequests creations;
    private final AttemptLimiter codeTriesByUser;
    private final AttemptLimiter codeTriesByIp;

    public TeamController(TeamService teamService, CreationRequests creations, Clock clock) {
        this.creations = creations;
        this.teamService = teamService;
        this.codeTriesByUser = new AttemptLimiter(clock, CODE_TRIES_PER_USER, Duration.ofMinutes(15));
        this.codeTriesByIp = new AttemptLimiter(clock, CODE_TRIES_PER_IP, Duration.ofMinutes(15));
    }

    public record MemoRequest(String text, Long revision) {}

    @GetMapping("/{teamId}/memo")
    public ResponseEntity<?> readMemo(@PathVariable Long teamId, HttpServletRequest request) {
        try {
            return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                    .body(teamService.readMemo(LoginSession.getUserId(request), teamId));
        } catch (TeamRuleException e) {
            return status(e.getStatus(), e.getMessage());
        }
    }

    @PutMapping("/{teamId}/memo")
    public ResponseEntity<?> saveMemo(@PathVariable Long teamId, @RequestBody MemoRequest memo,
                                      HttpServletRequest request) {
        if (memo == null || memo.text() == null || memo.text().length() > 4000
                || memo.revision() == null || memo.revision() < 0) {
            return status(HttpStatus.BAD_REQUEST, "팀 메모 내용을 확인해 주세요.");
        }
        try {
            return ResponseEntity.ok(teamService.saveMemo(LoginSession.getUserId(request), teamId,
                    memo.text(), memo.revision()));
        } catch (TeamRuleException e) {
            return status(e.getStatus(), e.getMessage());
        }
    }

    @GetMapping("/me")
    public MyTeamResponse myTeam(@RequestParam(required = false) Long teamId, HttpServletRequest httpRequest) {
        return teamService.myTeam(LoginSession.getUserId(httpRequest), teamId);
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody CreateTeamRequest request, HttpServletRequest httpRequest) {
        String name = request == null || request.name() == null ? "" : Letters.clean(request.name());
        if (name.isEmpty() || !Letters.hasVisible(name) || Letters.count(name) > 20) {
            return status(HttpStatus.BAD_REQUEST, "팀 이름은 1~20자로 입력해 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        boolean created;
        try {
            // 여러 팀을 만들 수 있으므로 응답을 못 받아 다시 보낸 요청이 팀을 하나 더 만들지 않게 한다
            created = creations.run(userId, "team", request.requestId(), request, () -> teamService.create(userId, name));
        } catch (TeamRuleException e) {
            return status(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.status(created ? HttpStatus.CREATED : HttpStatus.OK)
                .body(teamService.myTeam(userId, teamService.newestTeamId(userId)));
    }

    @PostMapping("/join")
    public ResponseEntity<?> join(@RequestBody JoinTeamRequest request, HttpServletRequest httpRequest) {
        if (request == null || request.inviteCode() == null || request.inviteCode().isBlank()) {
            return status(HttpStatus.BAD_REQUEST, "초대 코드를 입력해 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        String userKey = String.valueOf(userId);
        String ip = httpRequest.getRemoteAddr();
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
        Long joinedId;
        try {
            joinedId = teamService.join(userId, request.inviteCode()).getId();
        } catch (TeamRuleException e) {
            if (e.getStatus() != HttpStatus.NOT_FOUND) {
                undoCodeTry(userKey, ip);
            }
            return status(e.getStatus(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            undoCodeTry(userKey, ip);
            return status(HttpStatus.CONFLICT, TeamService.ALREADY_IN_TEAM);
        }
        undoCodeTry(userKey, ip);
        return ResponseEntity.ok(teamService.myTeam(userId, joinedId));
    }

    private void undoCodeTry(String userKey, String ip) {
        codeTriesByUser.undo(userKey);
        codeTriesByIp.undo(ip);
    }

    @PostMapping("/leave")
    public ResponseEntity<?> leave(@RequestBody(required = false) LeaveTeamRequest request,
            HttpServletRequest httpRequest) {
        if (request == null || request.teamId() == null) {
            return status(HttpStatus.BAD_REQUEST, "나갈 팀을 알 수 없습니다. 새로고침한 뒤 다시 해 주세요.");
        }
        try {
            teamService.leave(LoginSession.getUserId(httpRequest), request.teamId());
        } catch (TeamRuleException e) {
            return status(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/members/remove")
    public ResponseEntity<?> removeMember(@RequestBody RemoveMemberRequest request, HttpServletRequest httpRequest) {
        if (request == null || request.teamId() == null || request.userId() == null) {
            return status(HttpStatus.BAD_REQUEST, "내보낼 팀원을 알 수 없습니다. 새로고침한 뒤 다시 해 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            teamService.removeMember(userId, request.teamId(), request.userId());
        } catch (TeamRuleException e) {
            return status(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.ok(teamService.myTeam(userId, request.teamId()));
    }

    @PostMapping("/invite-code")
    public ResponseEntity<?> renewInviteCode(@RequestBody RenewInviteCodeRequest request,
            HttpServletRequest httpRequest) {
        if (request == null || request.teamId() == null) {
            return status(HttpStatus.BAD_REQUEST, "팀을 알 수 없습니다. 새로고침한 뒤 다시 해 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            teamService.renewInviteCode(userId, request.teamId());
        } catch (TeamRuleException e) {
            return status(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.ok(teamService.myTeam(userId, request.teamId()));
    }

    @GetMapping("/calendar")
    public ResponseEntity<?> calendar(@RequestParam(required = false) String month,
            @RequestParam(required = false) Long teamId, HttpServletRequest httpRequest) {
        YearMonth yearMonth = DateTexts.parseMonth(month);
        if (yearMonth == null) {
            return status(HttpStatus.BAD_REQUEST, "month 는 2026-12 같은 모양이어야 합니다.");
        }
        TeamMonthResponse response = teamService.teamMonth(LoginSession.getUserId(httpRequest), teamId, yearMonth);
        if (response == null) {
            return status(HttpStatus.NOT_FOUND, teamId == null ? "아직 팀이 없습니다." : TeamService.TEAM_CHANGED);
        }
        return ResponseEntity.ok(response);
    }

    private ResponseEntity<MessageResponse> status(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new MessageResponse(message));
    }

}
