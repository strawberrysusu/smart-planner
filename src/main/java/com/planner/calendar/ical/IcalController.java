package com.planner.calendar.ical;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.CalendarRuleException;
import com.planner.common.AttemptLimiter;
import com.planner.common.TooManyAttempts;
import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequestMapping("/api/calendar/ical")
public class IcalController {
    private static final int MAX_BODY = 256 * 1024;
    private final IcalExchange exchange;
    private final AttemptLimiter imports;
    private final AttemptLimiter exports;
    private final JsonMapper mapper;

    public IcalController(IcalExchange exchange, Clock clock, JsonMapper mapper) {
        this.exchange = exchange; this.mapper = mapper;
        imports = new AttemptLimiter(clock, 5, Duration.ofMinutes(1));
        exports = new AttemptLimiter(clock, 10, Duration.ofMinutes(1));
    }

    @GetMapping
    public ResponseEntity<?> export(@RequestParam(required = false) Long scheduleId, HttpServletRequest request) {
        long user = LoginSession.getUserId(request);
        var wait = exports.checkAndCount(Long.toString(user));
        if (wait != null) return TooManyAttempts.answer(wait, "내보내기 요청이 너무 많습니다.");
        return ResponseEntity.ok(exchange.exportRows(user, scheduleId));
    }

    @PostMapping(consumes = "application/json")
    public ResponseEntity<?> load(HttpServletRequest request) throws IOException {
        long user = LoginSession.getUserId(request);
        var wait = imports.checkAndCount(Long.toString(user));
        if (wait != null) return TooManyAttempts.answer(wait, "가져오기 요청이 너무 많습니다.");
        byte[] body = request.getInputStream().readNBytes(MAX_BODY + 1);
        if (body.length > MAX_BODY) return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(new MessageResponse("가져오기 요청이 너무 큽니다."));
        try { return ResponseEntity.ok(exchange.importRows(user, mapper.readValue(body, IcalExchange.Row[].class))); }
        catch (JacksonException e) { return ResponseEntity.badRequest().body(new MessageResponse("잘못된 일정 목록입니다.")); }
    }

    @ExceptionHandler(CalendarRuleException.class)
    ResponseEntity<?> error(CalendarRuleException e) { return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage())); }
}
