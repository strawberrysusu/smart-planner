package com.planner.calendar.trash;

import java.time.LocalDate;
import com.planner.auth.CodeMessageResponse;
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

    @GetMapping("/latest")
    public TrashService.Page latest(@RequestParam LocalDate date, HttpServletRequest request) {
        return trash.latestOn(LoginSession.getUserId(request), date);
    }

    @PostMapping("/{id}/restore")
    public ResponseEntity<Void> restore(@PathVariable long id, @RequestParam long revision,
            @RequestParam(defaultValue = "false") boolean keepBoth, HttpServletRequest request) {
        trash.restore(LoginSession.getUserId(request), id, revision, keepBoth);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(CalendarRuleException.class)
    public ResponseEntity<?> error(CalendarRuleException e) {
        if (e.getCode() != null) {
            return ResponseEntity.status(e.getStatus()).body(new CodeMessageResponse(e.getMessage(), e.getCode()));
        }
        return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
    }
}
