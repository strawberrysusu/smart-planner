package com.planner.goal;

import java.time.LocalDate;

import com.planner.common.CreationRequests;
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
import com.planner.common.InvalidField;
import com.planner.goal.GoalResponses.DoneRequest;
import com.planner.goal.GoalResponses.GoalListResponse;
import com.planner.goal.GoalResponses.GoalRequest;
import com.planner.goal.GoalResponses.GoalShareRequest;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/goals")
public class GoalController {

    private final CreationRequests creations;
    private final GoalService goalService;

    public GoalController(GoalService goalService, CreationRequests creations) {
        this.creations = creations;
        this.goalService = goalService;
    }

    @GetMapping
    public GoalListResponse list(HttpServletRequest httpRequest) {
        return goalService.list(LoginSession.getUserId(httpRequest));
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody GoalRequest request, HttpServletRequest httpRequest) {
        validate(request);
        Long userId = LoginSession.getUserId(httpRequest);
        boolean created;
        try {
            created = creations.run(userId, "goal", request.requestId(), request,
                    () -> goalService.create(userId, request.title().strip(), targetDateOf(request)));
        } catch (DataIntegrityViolationException e) {
            return message(HttpStatus.CONFLICT, GoalService.SAME_TITLE);
        }
        return ResponseEntity.status(created ? HttpStatus.CREATED : HttpStatus.OK).body(goalService.list(userId));
    }

    @PutMapping("/share")
    public ResponseEntity<?> share(@RequestBody(required = false) GoalShareRequest request,
            HttpServletRequest httpRequest) {
        if (request == null || request.shared() == null) {
            return message(HttpStatus.BAD_REQUEST, "공유 설정을 골라 주세요.");
        }
        return ResponseEntity.ok(goalService.changeShared(LoginSession.getUserId(httpRequest), request.shared(),
                request.teamIds()));
    }

    @PutMapping("/{id}/done")
    public ResponseEntity<?> changeDone(@PathVariable Long id, @RequestBody DoneRequest request,
            HttpServletRequest httpRequest) {
        if (request == null || request.done() == null) {
            return message(HttpStatus.BAD_REQUEST, "다 했는지 골라 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        goalService.changeDone(userId, id, request.done());
        return ResponseEntity.ok(goalService.list(userId));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable Long id, HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        goalService.delete(userId, id);
        return ResponseEntity.ok(goalService.list(userId));
    }

    private void validate(GoalRequest request) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            throw new InvalidField("title", "목표를 입력해 주세요.");
        }
        String title = request.title().strip();
        if (Letters.count(title) > Goal.TITLE_MAX) {
            throw new InvalidField("title", "목표는 " + Goal.TITLE_MAX + "자 이하여야 합니다.");
        }
        if (!Letters.hasLetterOrDigit(title)) {
            throw new InvalidField("title", "목표에는 글자나 숫자가 하나 이상 있어야 합니다.");
        }
        if (hasDate(request) && DateTexts.parseDate(request.targetDate()) == null) {
            throw new InvalidField("targetDate", "날짜가 올바르지 않습니다.");
        }
    }

    private boolean hasDate(GoalRequest request) {
        return request.targetDate() != null && !request.targetDate().isBlank();
    }

    private LocalDate targetDateOf(GoalRequest request) {
        return hasDate(request) ? DateTexts.parseDate(request.targetDate()) : null;
    }

    private ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}
