package com.planner.activity;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.planner.activity.ActivityResponses.ActivityPage;
import com.planner.auth.LoginSession;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/activity")
public class ActivityController {

    private final ActivityService activityService;

    public ActivityController(ActivityService activityService) {
        this.activityService = activityService;
    }

    @GetMapping
    public ActivityPage feed(@RequestParam(required = false) Long before,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String category, HttpServletRequest request) {
        return activityService.feed(LoginSession.getUserId(request), before, limit, category);
    }

}
