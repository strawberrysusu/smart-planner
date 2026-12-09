package com.planner.label;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import com.planner.label.LabelSettingResponses.LabelConflictResponse;
import com.planner.label.LabelSettingResponses.LabelListResponse;
import com.planner.label.LabelSettingResponses.LabelOrderRequest;
import com.planner.label.LabelSettingResponses.LabelRequest;

import jakarta.servlet.http.HttpServletRequest;

// 설정의 "라벨 관리" 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 회원 번호는 세션에서 꺼내므로 내 라벨만 바꿀 수 있다. 성공하면 바뀐 뒤의 내 라벨 전체를 돌려준다
@RestController
@RequestMapping("/api/labels")
public class LabelController {

    // 화면이 본 것(이름과 색, 붙은 날짜 수)을 보내지 않은 고치기·지우기 (보내기 전의 예전 화면이 열려 있는 경우)
    private static final String OLD_SCREEN = "화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.";

    private final LabelService labelService;

    public LabelController(LabelService labelService) {
        this.labelService = labelService;
    }

    // 새 라벨 만들기
    @PostMapping
    public ResponseEntity<?> create(@RequestBody LabelRequest request, HttpServletRequest httpRequest) {
        String error = validate(request);
        if (error != null) {
            return message(HttpStatus.BAD_REQUEST, error);
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            labelService.create(userId, Letters.clean(request.name()), request.color());
        } catch (LabelRuleException e) {
            return message(e.getStatus(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            // 같은 이름 금지 약속(DB)에 걸린 경우
            return message(HttpStatus.CONFLICT, "이미 같은 이름의 라벨이 있습니다.");
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(listOf(userId));
    }

    // 순서 바꾸기. 예: PUT /api/labels/order {"ids":[3,1,2],"previousIds":[1,2,3]}
    // previousIds = 화면이 보던 순서. 지금 순서와 다르면 409 (다른 화면에서 바꾼 순서를 모르고 덮어쓰지 않게)
    // (아래 {id} 보다 이 주소가 먼저 맞춰진다. 글자가 정확히 같은 주소가 우선이다)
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

    // 이름과 색 바꾸기. 예: PUT /api/labels/3 {"name":"헬스","color":"teal","previousName":"운동","previousColor":"green"}
    // previousName·previousColor = 고치기 칸을 열 때 본 이름과 색. 지금과 다르면 409, 보내지 않은 예전 화면은 400
    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody LabelRequest request,
            HttpServletRequest httpRequest) {
        String error = validate(request);
        if (error == null && (request.previousName() == null || request.previousColor() == null)) {
            error = OLD_SCREEN;
        }
        if (error != null) {
            return message(HttpStatus.BAD_REQUEST, error);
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

    // 지우기. 그 라벨이 붙은 날짜에서도 빠진다. 화면이 확인 창에 보여 준 "붙은 날짜 수"를 같이 보낸다.
    // 예: DELETE /api/labels/3?dayCount=8. 지금 날짜 수와 다르면 409(지금 숫자를 dayCount 로 돌려줌), 보내지 않은 예전 화면은 400
    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable Long id, @RequestParam(required = false) Long dayCount,
            HttpServletRequest httpRequest) {
        if (dayCount == null) {
            return message(HttpStatus.BAD_REQUEST, OLD_SCREEN);
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            labelService.delete(userId, id, dayCount);
        } catch (LabelRuleException e) {
            return ruleBroken(e);
        }
        return ResponseEntity.ok(listOf(userId));
    }

    // 라벨 규칙에 걸렸을 때의 답. 까닭 이름(code)이 있으면 같이 보낸다
    private ResponseEntity<?> ruleBroken(LabelRuleException e) {
        if (e.getCode() == null) {
            return message(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.status(e.getStatus())
                .body(new LabelConflictResponse(e.getMessage(), e.getCode(), e.getDayCount()));
    }

    // 이름과 색 검사. 문제가 있으면 안내 문장을, 없으면 null.
    // 이름은 보이지 않는 글자를 빼고 앞뒤 빈칸을 뗀 뒤(Letters.clean) 검사하고 그대로 저장한다.
    // 빈칸·보이지 않는 글자·한글 채움 문자(ㅤ)로만 된 이름은 받지 않는다 (독립 리뷰 E5: 달력에 빈 이름표가 보였다)
    private String validate(LabelRequest request) {
        if (request == null || request.name() == null || !Letters.hasVisible(Letters.clean(request.name()))) {
            return "라벨 이름을 입력해 주세요.";
        }
        // 글자 수는 사람이 보는 글자로 센다 (Letters 참고)
        if (Letters.count(Letters.clean(request.name())) > Label.NAME_MAX) {
            return "라벨 이름은 " + Label.NAME_MAX + "자 이하여야 합니다.";
        }
        if (request.color() == null || !Label.COLORS.contains(request.color())) {
            return "색을 다시 골라 주세요.";
        }
        return null;
    }

    private LabelListResponse listOf(Long userId) {
        return new LabelListResponse(labelService.list(userId), Label.MAX_PER_USER);
    }

    private ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}
