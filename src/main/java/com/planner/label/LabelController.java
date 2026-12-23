package com.planner.label;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.common.Letters;
import com.planner.common.InvalidField;
import com.planner.common.RuleException;
import com.planner.label.LabelSettingResponses.LabelConflictResponse;
import com.planner.label.LabelSettingResponses.LabelListResponse;
import com.planner.label.LabelSettingResponses.LabelOrderRequest;
import com.planner.label.LabelSettingResponses.LabelRequest;
import com.planner.label.LabelSettingResponses.LabelSpoonRequest;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/labels")
public class LabelController {

    private static final String OLD_SCREEN = "화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.";

    private final CreationRequests creations;
    private final LabelService labelService;

    public LabelController(LabelService labelService, CreationRequests creations) {
        this.creations = creations;
        this.labelService = labelService;
    }

    @GetMapping
    public LabelListResponse list(HttpServletRequest httpRequest) {
        return listOf(LoginSession.getUserId(httpRequest));
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody LabelRequest request, HttpServletRequest httpRequest) {
        validate(request);
        Long userId = LoginSession.getUserId(httpRequest);
        boolean created;
        try {
            created = creations.run(userId, "label", request.requestId(), request,
                    () -> labelService.create(userId, Letters.clean(request.name()), request.color()));
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            return message(HttpStatus.CONFLICT, "이미 같은 이름의 라벨이 있습니다.");
        }
        return ResponseEntity.status(created ? HttpStatus.CREATED : HttpStatus.OK).body(listOf(userId));
    }

    @PutMapping("/order")
    public ResponseEntity<?> reorder(@RequestBody LabelOrderRequest request, HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            labelService.reorder(userId, request == null ? null : request.ids(),
                    request == null ? null : request.previousIds());
        } catch (LabelRuleException e) {
            return ruleBroken(e);
        }
        return ResponseEntity.ok(listOf(userId));
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody LabelRequest request,
            HttpServletRequest httpRequest) {
        validate(request);
        if (request.previousName() == null || request.previousColor() == null) {
            return message(HttpStatus.BAD_REQUEST, OLD_SCREEN);
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            labelService.update(userId, id, Letters.clean(request.name()), request.color(), request.previousName(),
                    request.previousColor());
        } catch (LabelRuleException e) {
            return ruleBroken(e);
        } catch (DataIntegrityViolationException e) {
            return message(HttpStatus.CONFLICT, "이미 같은 이름의 라벨이 있습니다.");
        }
        return ResponseEntity.ok(listOf(userId));
    }

    @PutMapping("/{id}/spoon")
    public ResponseEntity<?> changeSpoonReward(@PathVariable Long id, @RequestBody LabelSpoonRequest request,
            HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            labelService.changeSpoonReward(userId, id, request.reward());
        } catch (LabelRuleException e) {
            return ruleBroken(e);
        }
        return ResponseEntity.ok(listOf(userId));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable Long id, @RequestParam(required = false) Long dayCount,
            @RequestParam(required = false) Long scheduleCount, HttpServletRequest httpRequest) {
        if (dayCount == null) {
            return message(HttpStatus.BAD_REQUEST, OLD_SCREEN);
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            labelService.delete(userId, id, dayCount, scheduleCount);
        } catch (LabelRuleException e) {
            return ruleBroken(e);
        }
        return ResponseEntity.ok(listOf(userId));
    }

    private ResponseEntity<?> ruleBroken(LabelRuleException e) {
        if (e.getCode() == null) {
            return message(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.status(e.getStatus())
                .body(new LabelConflictResponse(e.getMessage(), e.getCode(), e.getDayCount()));
    }

    private void validate(LabelRequest request) {
        if (request == null || request.name() == null || !Letters.hasVisible(Letters.clean(request.name()))) {
            throw new InvalidField("name", "라벨 이름을 입력해 주세요.");
        }
        if (Letters.count(Letters.clean(request.name())) > Label.NAME_MAX) {
            throw new InvalidField("name", "라벨 이름은 " + Label.NAME_MAX + "자 이하여야 합니다.");
        }
        if (request.color() == null || !Label.COLORS.contains(request.color())) {
            throw new InvalidField("color", "색을 다시 골라 주세요.");
        }
    }

    private LabelListResponse listOf(Long userId) {
        return new LabelListResponse(labelService.list(userId), labelService.other(userId), Label.MAX_PER_USER, Label.NAME_MAX);
    }

    private ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}
