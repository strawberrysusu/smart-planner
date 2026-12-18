package com.planner.spoon;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.common.RuleException;

import jakarta.servlet.http.HttpServletRequest;

// 코케다마 창구. 이번 달 것은 돌볼 수 있고(답은 바뀐 뒤의 모습), 지난달 것은 선반에서 보기만 한다
@RestController
@RequestMapping("/api/kokedama")
public class KokedamaController {

    private final KokedamaService kokedamaService;

    public KokedamaController(KokedamaService kokedamaService) {
        this.kokedamaService = kokedamaService;
    }

    public record WaterRequest(Integer waterUsed) {
    }

    public record FlowerRequest(Integer seedUsed) {
    }

    public record ColorRequest(String color) {
    }

    public record AccessoryRequest(String item, Boolean attached) {
    }

    @GetMapping
    public KokedamaService.View view(HttpServletRequest request) {
        return kokedamaService.view(LoginSession.getUserId(request));
    }

    @GetMapping("/shelf")
    public List<KokedamaService.Shelved> shelf(HttpServletRequest request) {
        return kokedamaService.shelf(LoginSession.getUserId(request));
    }

    @PostMapping("/water")
    public ResponseEntity<?> water(@RequestBody WaterRequest body, HttpServletRequest request) {
        if (body.waterUsed() == null) {
            return message(HttpStatus.BAD_REQUEST, "물을 준 횟수가 필요합니다.");
        }
        return answer(() -> kokedamaService.water(LoginSession.getUserId(request), body.waterUsed()));
    }

    @PostMapping("/flower")
    public ResponseEntity<?> flower(@RequestBody FlowerRequest body, HttpServletRequest request) {
        if (body.seedUsed() == null) {
            return message(HttpStatus.BAD_REQUEST, "꽃씨를 쓴 횟수가 필요합니다.");
        }
        return answer(() -> kokedamaService.changeFlower(LoginSession.getUserId(request), body.seedUsed()));
    }

    @PutMapping("/color")
    public ResponseEntity<?> color(@RequestBody ColorRequest body, HttpServletRequest request) {
        KokedamaColor color = Arrays.stream(KokedamaColor.values()).filter(each -> each.name().equals(body.color()))
                .findFirst().orElse(null);
        if (color == null) {
            return message(HttpStatus.BAD_REQUEST, "없는 색입니다.");
        }
        return answer(() -> kokedamaService.changeColor(LoginSession.getUserId(request), color));
    }

    @PutMapping("/accessory")
    public ResponseEntity<?> accessory(@RequestBody AccessoryRequest body, HttpServletRequest request) {
        SpoonShopItem item = Arrays.stream(SpoonShopItem.values())
                .filter(each -> each.accessory() && each.name().equals(body.item())).findFirst().orElse(null);
        if (item == null || body.attached() == null) {
            return message(HttpStatus.BAD_REQUEST, "없는 액세서리입니다.");
        }
        return answer(() -> kokedamaService.attach(LoginSession.getUserId(request), item, body.attached()));
    }

    private static ResponseEntity<?> answer(Supplier<KokedamaService.View> work) {
        try {
            return ResponseEntity.ok(work.get());
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        }
    }

    private static ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}
