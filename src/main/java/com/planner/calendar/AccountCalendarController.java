package com.planner.calendar;

import com.planner.auth.GoogleAccountService;
import com.planner.auth.LoginSession;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccountCalendarController {
    private final ScheduleRepository schedules;
    private final GoogleAccountService google;

    public AccountCalendarController(ScheduleRepository schedules, GoogleAccountService google) {
        this.schedules = schedules;
        this.google = google;
    }

    record Summary(long activeCount, boolean googleLinked) {}

    @GetMapping("/api/calendar/account-summary")
    public ResponseEntity<Summary> summary(HttpServletRequest request) {
        Long userId = LoginSession.getUserId(request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Summary(schedules.countByUserId(userId), google.isLinked(userId)));
    }
}
