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

// 추천 화면의 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 회원 번호는 세션에서 꺼내므로 내 목록만 읽고 바꿀 수 있다. 바꾸는 요청이 성공하면 바뀐 뒤의 내 추천 목록 전부를 돌려준다
@RestController
@RequestMapping("/api/recommend")
public class RecommendController {

    private final RecommendService recommendService;

    public RecommendController(RecommendService recommendService) {
        this.recommendService = recommendService;
    }

    // 내 추천 목록 전부. 아직 기본 목록을 받기 전이면 ready = false 이고 목록이 비어 있다
    @GetMapping
    public RecommendResponse list(HttpServletRequest httpRequest) {
        return recommendService.list(LoginSession.getUserId(httpRequest));
    }

    // 처음 쓰기: 내 상황의 기본 목록을 복사해 달라 (이미 받았으면 그대로). 예: POST /api/recommend/start
    // GET 에서는 데이터를 바꾸지 않는다는 규칙이 있어서, 복사는 이렇게 따로 POST 로 한다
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

    // 내 목록 하나에 항목 더하기. 예: POST /api/recommend/categories/3/items {"title":"마라탕"}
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
            // 같은 이름 금지 약속(DB)에 걸린 경우
            return message(HttpStatus.CONFLICT, RecommendService.SAME_TITLE);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(recommendService.list(userId));
    }

    // 항목 지우기. 예: DELETE /api/recommend/items/12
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

    // 항목 이름 검사. 문제가 있으면 안내 문장을, 없으면 null.
    // strip 은 앞뒤 빈칸(전각 빈칸 포함)을 뗀다
    private String validate(ItemRequest request) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            return "추천 항목을 입력해 주세요.";
        }
        String title = request.title().strip();
        // 글자 수는 사람이 보는 글자로 센다 (Letters 참고)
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
