package com.planner;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PlannerPageController {

    @GetMapping({ "/calendar", "/calendar/", "/task", "/task/", "/demo", "/demo/" })
    public String plannerPage() {
        return "forward:/index.html";
    }
}
