package com.planner.spoon;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;

import jakarta.servlet.http.HttpServletRequest;

// 스푼 현황을 알려 주는 창구. 스푼을 주는 일은 일정 완료(CalendarController)에서만 한다
@RestController
public class SpoonController {

    private final SpoonService spoonService;

    public SpoonController(SpoonService spoonService) {
        this.spoonService = spoonService;
    }

    @GetMapping("/api/spoons")
    public SpoonService.Status status(HttpServletRequest request) {
        return spoonService.status(LoginSession.getUserId(request));
    }

}
