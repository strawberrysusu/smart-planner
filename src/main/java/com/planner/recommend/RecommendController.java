package com.planner.recommend;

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
import com.planner.common.Letters;
import com.planner.common.CreationRequests;
import com.planner.common.InvalidField;
import com.planner.recommend.RecommendResponses.DisabledRequest;
import com.planner.recommend.RecommendResponses.ItemRequest;
import com.planner.recommend.RecommendResponses.RecommendResponse;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/recommend")
public class RecommendController {

    private final CreationRequests creations;
    private final RecommendService recommendService;

    public RecommendController(RecommendService recommendService, CreationRequests creations) {
        this.creations = creations;
        this.recommendService = recommendService;
    }

    @GetMapping
    public RecommendResponse list(HttpServletRequest httpRequest) {
        return recommendService.list(LoginSession.getUserId(httpRequest));
    }

    @PostMapping("/start")
    public ResponseEntity<?> start(HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        recommendService.start(userId);
        return ResponseEntity.ok(recommendService.list(userId));
    }

    @PostMapping("/categories/{categoryId}/items")
    public ResponseEntity<?> addItem(@PathVariable Long categoryId, @RequestBody ItemRequest request,
            HttpServletRequest httpRequest) {
        validate(request);
        Long userId = LoginSession.getUserId(httpRequest);
        boolean created;
        try {
            created = creations.run(userId, "recommend/" + categoryId, request.requestId(), request,
                    () -> recommendService.addItem(userId, categoryId, request.title().strip()));
        } catch (DataIntegrityViolationException e) {
            return message(HttpStatus.CONFLICT, RecommendService.SAME_TITLE);
        }
        return ResponseEntity.status(created ? HttpStatus.CREATED : HttpStatus.OK).body(recommendService.list(userId));
    }

    @PutMapping("/items/{itemId}/disabled")
    public ResponseEntity<?> setDisabled(@PathVariable Long itemId, @RequestBody DisabledRequest request,
            HttpServletRequest httpRequest) {
        if (request == null || request.disabled() == null) {
            throw new InvalidField("disabled", "사용 여부를 정해 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        recommendService.setDisabled(userId, itemId, request.disabled());
        return ResponseEntity.ok(recommendService.list(userId));
    }

    @DeleteMapping("/items/{itemId}")
    public ResponseEntity<?> deleteItem(@PathVariable Long itemId, HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        recommendService.deleteItem(userId, itemId);
        return ResponseEntity.ok(recommendService.list(userId));
    }

    private void validate(ItemRequest request) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            throw new InvalidField("title", "추천 항목을 입력해 주세요.");
        }
        String title = request.title().strip();
        if (Letters.count(title) > RecommendItem.TITLE_MAX) {
            throw new InvalidField("title", "추천 항목은 " + RecommendItem.TITLE_MAX + "자 이하여야 합니다.");
        }
        if (!Letters.hasLetterOrDigit(title)) {
            throw new InvalidField("title", "추천 항목에는 글자나 숫자가 하나 이상 있어야 합니다.");
        }
    }

    private ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}
