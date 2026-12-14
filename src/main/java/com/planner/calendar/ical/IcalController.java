// ====================================================================================
// 이 파일 한눈에 보기: IcalController.java
// ====================================================================================
// [한마디로]
// 다른 달력 앱과 주고받는 .ics 파일의 일정 목록을 접수하는 곳이에요.
// 식당에 단체 주문서가 오면 직원이 분량과 형식을 살펴보고 주방에 넘기는 것과 같아요.
//
// [사이트에서 언제 실행되나요]
// "일정 파일"에서 내보내기를 누르면 export, 미리보기를 확인한 뒤 "내 캘린더로 가져오기"를
// 누르면 load 가 실행돼요. 파일을 고르고 글자를 읽는 일은 브라우저에서 먼저 해요.
//
// [앞뒤로 이어지는 파일]
// IcsPanel.tsx 와 ics.ts(파일과 목록 사이 변환) ↔ 이 파일 ↔ IcalExchange(일정 읽기·검사·저장).
// 일정이 두 건이고 한 건은 이미 들어 있다면 화면으로 {"created":1,"skipped":1}이 돌아갈 수 있어요.
//
// [이 파일에 나오는 낯선 말]
// - JSON 은 {"title":"소풍"}처럼 칸 이름과 값을 글자로 적는 방식이에요. 여기서는 일정 목록을 주고받아요.
// - GET 은 정보를 달라는 요청, POST 는 데이터를 보내 처리해 달라는 요청이에요. 주소가 같아도 할 일이 달라요.
// - 응답의 상태 번호를 보면 성공(200), 잘못된 내용(400), 너무 큰 요청(413), 너무 잦은 시도(429)를 구분할 수 있어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// package 는 함께 쓰는 코드를 모은 묶음이에요. ical 은 달력 파일을 담당해요.
package com.planner.calendar.ical;

// import 는 필요한 도구의 위치를 알려 줘요. Clock 은 현재 시각, Duration 은 시간의 길이를 다뤄요.
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// LoginSession 은 로그인한 사람을 확인하고, AttemptLimiter 는 일정 시간 안의 시도 횟수를 세요.
import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.CalendarRuleException;
import com.planner.common.AttemptLimiter;
import com.planner.common.TooManyAttempts;
import jakarta.servlet.http.HttpServletRequest;
// Jackson 은 글자로 된 JSON 과 자바 객체를 서로 바꾸는 도구예요.
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

// @RestController 는 요청을 받고 답을 보내는 창구, @RequestMapping 은 공통 주소를 표시해요.
@RestController
@RequestMapping("/api/calendar/ical")
public class IcalController {
    // static final 은 함께 쓰는 고정값이에요. 1 KiB 는 1,024바이트라서 256 KiB 는 262,144바이트예요.
    // 브라우저에서 검사한 원본 파일과 서버로 보낸 JSON 은 크기가 다를 수 있어 여기서도 검사해요.
    private static final int MAX_BODY = 256 * 1024;
    // exchange 는 주방이에요. 가져오기와 내보내기는 횟수를 따로 세고 mapper 로 보낸 내용을 읽어요.
    private final IcalExchange exchange;
    private final AttemptLimiter imports;
    private final AttemptLimiter exports;
    private final JsonMapper mapper;

    // 이 클래스와 이름이 같은 생성자예요. 스프링이 서비스와 시계, 변환 도구를 넣어 줘요.
    public IcalController(IcalExchange exchange, Clock clock, JsonMapper mapper) {
        this.exchange = exchange; this.mapper = mapper;
        // 한 회원의 1분 안 시도를 가져오기 5회, 내보내기 10회까지 허용해요.
        imports = new AttemptLimiter(clock, 5, Duration.ofMinutes(1));
        exports = new AttemptLimiter(clock, 10, Duration.ofMinutes(1));
    }

    // export 는 내 일정 목록을 받아 가는 입구예요. ?scheduleId=42 를 붙이면 42번 하나만 요청해요.
    // required=false 이므로 번호를 안 써도 돼요. 그 경우 Long 칸이 null 로 비어 있고 전체를 요청해요.
    @GetMapping
    public ResponseEntity<?> export(@RequestParam(required = false) Long scheduleId, HttpServletRequest request) {
        // 번호표에서 로그인한 회원 번호를 꺼내요. 내보낼 수 있는 것은 이 사람 소유 일정뿐이에요.
        long user = LoginSession.getUserId(request);
        // wait 가 비어 있으면 진행하고, 기다릴 시간이 돌아오면 429와 안내를 보내 여기서 끝내요.
        var wait = exports.checkAndCount(Long.toString(user));
        if (wait != null) return TooManyAttempts.answer(wait, "내보내기 요청이 너무 많습니다.");
        // ok 는 성공 응답이에요. 목록을 받은 브라우저가 실제 다운로드할 .ics 파일을 만들어요.
        return ResponseEntity.ok(exchange.exportRows(user, scheduleId));
    }

    // load 는 가져올 목록을 JSON 으로 받아요. throws IOException 은 읽는 도중 통신 문제가 날 수 있다는 표시예요.
    @PostMapping(consumes = "application/json")
    public ResponseEntity<?> load(HttpServletRequest request) throws IOException {
        long user = LoginSession.getUserId(request);
        // 내용을 살피기 전에 횟수를 세요. 잘못된 요청도 이 줄을 통과했다면 한 번으로 계산해요.
        var wait = imports.checkAndCount(Long.toString(user));
        if (wait != null) return TooManyAttempts.answer(wait, "가져오기 요청이 너무 많습니다.");
        // byte[] 는 작은 숫자들을 담는 배열이에요. 허용량보다 딱 한 바이트 더 읽어 초과인지 알아내요.
        byte[] body = request.getInputStream().readNBytes(MAX_BODY + 1);
        // 262,145바이트가 읽혔다면 남은 부분은 다 읽을 필요가 없어요. 저장하기 전에 413으로 돌려보내요.
        if (body.length > MAX_BODY) return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(new MessageResponse("가져오기 요청이 너무 큽니다."));
        // try 안에서 JSON 을 "일정 한 건(Row)"의 배열로 바꾼 다음 주방에 넘겨요.
        try { return ResponseEntity.ok(exchange.importRows(user, mapper.readValue(body, IcalExchange.Row[].class))); }
        // JSON 을 읽지 못한 경우는 catch 에서 잡아 400과 설명으로 돌려줘요.
        catch (JacksonException e) { return ResponseEntity.badRequest().body(new MessageResponse("잘못된 일정 목록입니다.")); }
    }

    // error 는 날짜가 거꾸로 된 일정처럼 주방에서 달력 규칙 위반을 알릴 때 불려요.
    // 예외에 담긴 상태 번호와 안내 문장을 그대로 응답에 담아요. <?> 는 돌려줄 내용의 종류를 열어 둔 문법이에요.
    @ExceptionHandler(CalendarRuleException.class)
    ResponseEntity<?> error(CalendarRuleException e) { return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage())); }
}
