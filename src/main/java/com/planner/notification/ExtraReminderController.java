package com.planner.notification;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.CalendarRuleException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/schedules/{id}/extra-reminders")
class ExtraReminderController {
    private final ExtraReminderSettings settings;
    ExtraReminderController(ExtraReminderSettings settings) { this.settings = settings; }

    @GetMapping
    ExtraReminderSettings.Settings list(@PathVariable Long id, HttpServletRequest request) {
        return settings.list(LoginSession.getUserId(request), id);
    }

    @PutMapping("/{minutes}")
    ExtraReminderSettings.Settings add(@PathVariable Long id, @PathVariable int minutes, HttpServletRequest request) {
        return settings.set(LoginSession.getUserId(request), id, minutes, true);
    }

    @DeleteMapping("/{minutes}")
    ExtraReminderSettings.Settings remove(@PathVariable Long id, @PathVariable int minutes, HttpServletRequest request) {
        return settings.set(LoginSession.getUserId(request), id, minutes, false);
    }

    @ExceptionHandler(CalendarRuleException.class)
    ResponseEntity<MessageResponse> rule(CalendarRuleException e) {
        return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
    }
}
