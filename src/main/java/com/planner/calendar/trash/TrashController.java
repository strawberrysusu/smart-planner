package com.planner.calendar.trash;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.CalendarRuleException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/calendar/trash")
public class TrashController {
    private final TrashService trash;
    public TrashController(TrashService trash) { this.trash = trash; }

    @GetMapping
    public TrashService.Page list(@RequestParam(defaultValue = "0") int page, HttpServletRequest request) {
        return trash.list(LoginSession.getUserId(request), page);
    }

    @PostMapping("/{id}/restore")
    public ResponseEntity<Void> restore(@PathVariable long id, @RequestParam long revision, HttpServletRequest request) {
        trash.restore(LoginSession.getUserId(request), id, revision);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(CalendarRuleException.class)
    public ResponseEntity<MessageResponse> error(CalendarRuleException e) {
        return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
    }
}
