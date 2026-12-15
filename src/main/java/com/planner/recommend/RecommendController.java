package com.planner.recommend;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.common.Letters;
import com.planner.common.RuleException;
import com.planner.recommend.RecommendResponses.ItemRequest;
import com.planner.recommend.RecommendResponses.RecommendResponse;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/recommend")
public class RecommendController {

    private final RecommendService recommendService;

    public RecommendController(RecommendService recommendService) {
        this.recommendService = recommendService;
    }

    @GetMapping
    public RecommendResponse list(HttpServletRequest httpRequest) {
        return recommendService.list(LoginSession.getUserId(httpRequest));
    }

    @PostMapping("/start")
    public ResponseEntity<?> start(HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            recommendService.start(userId);
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.ok(recommendService.list(userId));
    }

    @PostMapping("/categories/{categoryId}/items")
    public ResponseEntity<?> addItem(@PathVariable Long categoryId, @RequestBody ItemRequest request,
            HttpServletRequest httpRequest) {
        String error = validate(request);
        if (error != null) {
            return message(HttpStatus.BAD_REQUEST, error);
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            recommendService.addItem(userId, categoryId, request.title().strip());
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            return message(HttpStatus.CONFLICT, RecommendService.SAME_TITLE);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(recommendService.list(userId));
    }

    @DeleteMapping("/items/{itemId}")
    public ResponseEntity<?> deleteItem(@PathVariable Long itemId, HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            recommendService.deleteItem(userId, itemId);
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.ok(recommendService.list(userId));
    }

    private String validate(ItemRequest request) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            return "추천 항목을 입력해 주세요.";
        }
        String title = request.title().strip();
        if (Letters.count(title) > RecommendItem.TITLE_MAX) {
            return "추천 항목은 " + RecommendItem.TITLE_MAX + "자 이하여야 합니다.";
        }
        if (!Letters.hasLetterOrDigit(title)) {
            return "추천 항목에는 글자나 숫자가 하나 이상 있어야 합니다.";
        }
        return null;
    }

    private ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}
