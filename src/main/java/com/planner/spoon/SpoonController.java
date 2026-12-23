package com.planner.spoon;

import java.util.Arrays;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;

import jakarta.servlet.http.HttpServletRequest;


@RestController
public class SpoonController {

    private final SpoonService spoonService;
    private final SpoonShopService shopService;

    public SpoonController(SpoonService spoonService, SpoonShopService shopService) {
        this.spoonService = spoonService;
        this.shopService = shopService;
    }

    public record BuyRequest(String item, String requestId) {
    }

    public record TargetRequest(String mode, String when) {
    }

    @PostMapping("/api/spoons/start")
    public SpoonService.Status start(HttpServletRequest request) {
        return spoonService.begin(LoginSession.getUserId(request));
    }

    @PostMapping("/api/spoons/target")
    public SpoonService.Status target(@RequestBody TargetRequest body, HttpServletRequest request) {
        return spoonService.target(LoginSession.getUserId(request), body.mode(), body.when());
    }

    @GetMapping("/api/spoons")
    public SpoonService.Status status(HttpServletRequest request) {
        return spoonService.status(LoginSession.getUserId(request));
    }

    @GetMapping("/api/spoons/shop")
    public SpoonShopService.Shop shop(HttpServletRequest request) {
        return shopService.shop(LoginSession.getUserId(request));
    }

    @PostMapping("/api/spoons/shop")
    public ResponseEntity<?> buy(@RequestBody BuyRequest body, HttpServletRequest request) {
        SpoonShopItem item = Arrays.stream(SpoonShopItem.values()).filter(each -> each.name().equals(body.item()))
                .findFirst().orElse(null);
        if (item == null) {
            return message(HttpStatus.BAD_REQUEST, "상점에 없는 물건입니다.");
        }
        if (body.requestId() == null || !body.requestId().matches("[A-Za-z0-9-]{1,64}")) {
            return message(HttpStatus.BAD_REQUEST, "요청 번호가 올바르지 않습니다.");
        }
        return ResponseEntity.ok(shopService.buy(LoginSession.getUserId(request), item, body.requestId()));
    }

    private static ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}
