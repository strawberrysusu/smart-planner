package com.planner.calendar.repeat;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.CalendarResponses.ScheduleResponse;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/calendar/repeat/{id}")
class RepeatController {
    private final RepeatService service;
    private final OccurrenceEditService edits;

    RepeatController(RepeatService service, OccurrenceEditService edits) {
        this.service = service;
        this.edits = edits;
    }

    @GetMapping public RepeatService.View view(@PathVariable Long id,HttpServletRequest r) { return service.view(LoginSession.getUserId(r),id); }

    @PostMapping public RepeatService.Result create(@PathVariable Long id,@RequestBody RepeatService.Create body,HttpServletRequest r) {
        return service.create(LoginSession.getUserId(r),id,body);
    }

    @PutMapping("/edit")
    public ScheduleResponse edit(@PathVariable Long id, @RequestBody OccurrenceEditService.Edit body,
            HttpServletRequest request) {
        return edits.edit(LoginSession.getUserId(request), id, body);
    }

    @PutMapping public RepeatService.Result change(@PathVariable Long id,@RequestBody RepeatService.Change body,HttpServletRequest r) {
        return service.change(LoginSession.getUserId(r),id,body);
    }

    @ExceptionHandler(CalendarRuleException.class) ResponseEntity<?> rule(CalendarRuleException e) {
        return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
    }
}
