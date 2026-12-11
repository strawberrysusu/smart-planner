package com.planner.calendar.search;

import java.time.LocalDate;
import java.time.YearMonth;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.DateTexts;

import jakarta.servlet.http.HttpServletRequest;

@RestController
public class CalendarSearchController {
    private final CalendarSearchService service;

    public CalendarSearchController(CalendarSearchService service) {
        this.service = service;
    }

    // from/to 는 포함 경계. 생략하면 특정 달이나 최근 기간으로 제한하지 않는다.
    @GetMapping("/api/calendar/search")
    public ResponseEntity<?> search(HttpServletRequest request,
            @RequestParam(defaultValue = "personal") String scope, @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) String from, @RequestParam(required = false) String to,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        if (!scope.equals("personal") && !scope.equals("team")) return invalid("검색할 캘린더가 올바르지 않습니다.");
        if (page < 0 || page > CalendarSearchService.MAX_PAGE || size < 1 || size > 50)
            return invalid("페이지는 0~10000, 페이지 크기는 1~50 사이여야 합니다.");
        if (q.length() > 100) return invalid("검색어는 100자 이하여야 합니다.");
        LocalDate first = DateTexts.parseDate(from), last = DateTexts.parseDate(to);
        if ((from != null && first == null) || (to != null && last == null)
                || (first != null && last != null && last.isBefore(first))) return invalid("검색 날짜 범위가 올바르지 않습니다.");

        // 날짜 검색도 일정의 시작일이 아니라 그 날짜를 실제 점유하는지 본다.
        String term = q.strip();
        LocalDate day = DateTexts.parseDate(term);
        YearMonth month = DateTexts.parseMonth(term);
        if (day != null || month != null) {
            LocalDate start = day != null ? day : month.atDay(1);
            LocalDate end = day != null ? day : month.atEndOfMonth();
            if (first == null || first.isBefore(start)) first = start;
            if (last == null || last.isAfter(end)) last = end;
            term = "";
        }
        return ResponseEntity.ok(service.search(LoginSession.getUserId(request), scope.equals("team"), term, first, last, page, size));
    }

    private static ResponseEntity<MessageResponse> invalid(String message) {
        return ResponseEntity.badRequest().body(new MessageResponse(message));
    }
}
