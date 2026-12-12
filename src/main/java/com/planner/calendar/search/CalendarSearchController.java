// ====================================================================================
// 이 파일 한눈에 보기: CalendarSearchController.java
// ====================================================================================
// [한마디로]
// 화면의 검색창과 서버를 연결해요. 식당 직원에게 "이번 달 예약 중 소풍을 찾아 주세요"라고 하면
// 직원이 어느 장부를 어느 날짜부터 볼지 정리한 뒤 담당자에게 넘기는 과정이에요.
//
// [사이트에서 언제 실행되나요]
// 일정 검색에서 제목이나 날짜를 넣거나, 검색 기간·캘린더·페이지를 바꿀 때 불려요.
// 예를 들어 /api/calendar/search?q=2026-12&from=2026-12-10 은 12월 10일부터 31일까지를 뜻해요.
//
// [앞뒤로 이어지는 파일]
// SearchModal.tsx(검색창) → 이 파일 → CalendarSearchService(보여 줄 수 있는 일정 찾기).
// 날짜를 글자에서 날짜 값으로 바꿀 때는 DateTexts 를 불러요. 잘못된 조건은 여기서 바로 돌려보내요.
//
// [이 파일에 나오는 낯선 말]
// - GET 은 브라우저가 서버에 내용을 보여 달라고 보낼 때 쓰는 요청 방식이에요.
// - 주소 뒤 ? 다음에 이름=값을 적고 조건이 더 있으면 &로 이어 써요. 이런 값을 요청 매개변수라고 해요.
// - LocalDate 는 일자까지 있는 날짜, YearMonth 는 연도와 월만 있는 값이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// package 는 이 코드의 소속이에요. search 에 일정 검색에 필요한 코드를 모아 두었어요.
package com.planner.calendar.search;

// import 는 다른 곳에서 만든 도구의 위치를 알려 줘요.
import java.time.LocalDate;
import java.time.YearMonth;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// LoginSession 은 로그인 번호표를 확인하고 MessageResponse 는 안내 문장을 담아요.
import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.DateTexts;

import jakarta.servlet.http.HttpServletRequest;

// @RestController 는 요청을 받아 결과를 보내는 창구로 쓰겠다는 표시예요.
@RestController
public class CalendarSearchController {
    // private 은 이 클래스 안에서만 쓰고 final 은 받은 서비스를 다른 것으로 바꾸지 않겠다는 뜻이에요.
    private final CalendarSearchService service;

    // 생성자예요. 스프링이 준비한 검색 담당자를 받아 두고 다음 요청에도 사용해요.
    public CalendarSearchController(CalendarSearchService service) {
        this.service = service;
    }

    // search 는 주소의 조건을 읽어 개인 또는 팀 검색을 요청해요. @GetMapping 에 적힌 주소로 GET 이 오면 실행돼요.
    // ResponseEntity 는 응답 번호와 내용을 함께 담아요. <?> 는 성공과 실패에 서로 다른 종류의 내용을 담을 수 있게 해요.
    // from/to 는 포함 경계. 생략하면 특정 달이나 최근 기간으로 제한하지 않는다.
    @GetMapping("/api/calendar/search")
    public ResponseEntity<?> search(HttpServletRequest request,
            // defaultValue 는 값이 없거나 빈 글자일 때 쓸 기본값이에요. 개인 달력에서 검색어 없이 시작해요.
            @RequestParam(defaultValue = "personal") String scope, @RequestParam(defaultValue = "") String q,
            // required=false 는 생략해도 된다는 표시예요. 시작일과 종료일 중 한쪽만 보낼 수도 있어요.
            @RequestParam(required = false) String from, @RequestParam(required = false) String to,
            // page 는 0부터 세는 페이지 번호, size 는 한 번에 보여 줄 개수예요. 기본은 첫 20건이에요.
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        // 1단계. 범위가 personal 도 team 도 아니면 멈춰요. ! 는 반대, && 는 양쪽이 모두 참일 때예요.
        if (!scope.equals("personal") && !scope.equals("team")) return invalid("검색할 캘린더가 올바르지 않습니다.");
        // 너무 먼 페이지나 지나치게 큰 목록을 요청하지 않도록 제한해요. || 는 하나라도 참이면 돼요.
        if (page < 0 || page > CalendarSearchService.MAX_PAGE || size < 1 || size > 50)
            return invalid("페이지는 0~10000, 페이지 크기는 1~50 사이여야 합니다.");
        // 자바의 length() 기준으로 먼저 길이를 재요. 일부 이모지는 두 칸 이상으로 계산돼요.
        if (q.length() > 100) return invalid("검색어는 100자 이하여야 합니다.");
        // 2단계. 검색 기간을 날짜로 읽어요. null 은 비어 있다는 뜻이에요.
        LocalDate first = DateTexts.parseDate(from), last = DateTexts.parseDate(to);
        // 날짜를 안 쓴 경우와 썼지만 해석할 수 없는 경우를 구분해요. 2월 30일이나 시작일보다 이른 종료일은 400이에요.
        if ((from != null && first == null) || (to != null && last == null)
                || (first != null && last != null && last.isBefore(first))) return invalid("검색 날짜 범위가 올바르지 않습니다.");

        // 3단계. 검색어의 양끝 공백을 떼고 날짜 또는 연월로 읽히는지 시도해요. "소풍"이면 둘 다 비어서 제목으로 남아요.
        // 날짜 검색도 일정의 시작일이 아니라 그 날짜를 실제 점유하는지 본다.
        String term = q.strip();
        LocalDate day = DateTexts.parseDate(term);
        YearMonth month = DateTexts.parseMonth(term);
        // "2026-12-10"이면 그 하루, "2026-12"이면 1일부터 31일까지예요.
        // 조건 ? A : B 는 조건에 맞으면 A, 아니면 B 를 고르는 문법이에요.
        if (day != null || month != null) {
            LocalDate start = day != null ? day : month.atDay(1);
            LocalDate end = day != null ? day : month.atEndOfMonth();
            // 이미 지정했던 범위와 겹치는 날만 남겨요. 두 시작일 중 늦은 날, 두 종료일 중 이른 날을 골라요.
            // 조건은 각각 올바르지만 겹치는 날이 없다면 서비스가 빈 목록을 보내요.
            if (first == null || first.isBefore(start)) first = start;
            if (last == null || last.isAfter(end)) last = end;
            // 날짜로 쓴 글자를 제목에서도 찾으면 제목에 날짜가 없는 일정이 빠져요. 그래서 검색어를 비워요.
            term = "";
        }
        // 4단계. 로그인한 사람의 번호와 정리한 조건을 주방에 넘겨요. 성공하면 200과 결과 목록을 돌려줘요.
        return ResponseEntity.ok(service.search(LoginSession.getUserId(request), scope.equals("team"), term, first, last, page, size));
    }

    // invalid 는 잘못된 조건을 만났을 때 400 응답을 만드는 도우미예요. 화면에 이유도 보여 줄 수 있게 해요.
    private static ResponseEntity<MessageResponse> invalid(String message) {
        return ResponseEntity.badRequest().body(new MessageResponse(message));
    }
}
