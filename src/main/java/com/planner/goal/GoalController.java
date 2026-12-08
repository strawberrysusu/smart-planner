package com.planner.goal;

import java.time.LocalDate;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.DateTexts;
import com.planner.common.Letters;
import com.planner.common.RuleException;
import com.planner.goal.GoalResponses.DoneRequest;
import com.planner.goal.GoalResponses.GoalListResponse;
import com.planner.goal.GoalResponses.GoalRequest;

import jakarta.servlet.http.HttpServletRequest;

// 목표 화면의 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 회원 번호는 세션에서 꺼내므로 내 목표만 읽고 바꿀 수 있다. 바꾸는 요청이 성공하면 바뀐 뒤의 내 목표 전부를 돌려준다
@RestController
@RequestMapping("/api/goals")
public class GoalController {

    private final GoalService goalService;

    public GoalController(GoalService goalService) {
        this.goalService = goalService;
    }

    // 내 목표 전부
    @GetMapping
    public GoalListResponse list(HttpServletRequest httpRequest) {
        return goalService.list(LoginSession.getUserId(httpRequest));
    }

    // 목표 만들기. 예: POST /api/goals {"title":"토익 900점","targetDate":"2027-03-31"} (날짜는 빼도 된다)
    @PostMapping
    public ResponseEntity<?> create(@RequestBody GoalRequest request, HttpServletRequest httpRequest) {
        String error = validate(request);
        if (error != null) {
            return message(HttpStatus.BAD_REQUEST, error);
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            goalService.create(userId, request.title().strip(), targetDateOf(request));
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            // 같은 이름 금지 약속(DB)에 걸린 경우
            return message(HttpStatus.CONFLICT, GoalService.SAME_TITLE);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(goalService.list(userId));
    }

    // 다 했음 / 안 했음 바꾸기. 예: PUT /api/goals/3/done {"done":true}
    @PutMapping("/{id}/done")
    public ResponseEntity<?> changeDone(@PathVariable Long id, @RequestBody DoneRequest request,
            HttpServletRequest httpRequest) {
        if (request == null || request.done() == null) {
            return message(HttpStatus.BAD_REQUEST, "다 했는지 골라 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            goalService.changeDone(userId, id, request.done());
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.ok(goalService.list(userId));
    }

    // 지우기. 예: DELETE /api/goals/3
    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable Long id, HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            goalService.delete(userId, id);
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.ok(goalService.list(userId));
    }

    // 이름과 날짜 검사. 문제가 있으면 안내 문장을, 없으면 null. strip 은 앞뒤 빈칸(전각 빈칸 포함)을 뗀다
    private String validate(GoalRequest request) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            return "목표를 입력해 주세요.";
        }
        String title = request.title().strip();
        // 글자 수는 사람이 보는 글자로 센다 (Letters 참고)
        if (Letters.count(title) > Goal.TITLE_MAX) {
            return "목표는 " + Goal.TITLE_MAX + "자 이하여야 합니다.";
        }
        if (!Letters.hasLetterOrDigit(title)) {
            return "목표에는 글자나 숫자가 하나 이상 있어야 합니다.";
        }
        if (hasDate(request) && DateTexts.parseDate(request.targetDate()) == null) {
            return "날짜가 올바르지 않습니다.";
        }
        return null;
    }

    // 날짜 칸에 무언가 적혀 있는지 (null 이나 빈 글자면 "날짜 없음")
    private boolean hasDate(GoalRequest request) {
        return request.targetDate() != null && !request.targetDate().isBlank();
    }

    // 검사를 통과한 날짜 글자를 날짜 값으로. 비어 있으면 null
    private LocalDate targetDateOf(GoalRequest request) {
        return hasDate(request) ? DateTexts.parseDate(request.targetDate()) : null;
    }

    private ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}
