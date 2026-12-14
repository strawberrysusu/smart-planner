package com.planner.calendar;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.CodeMessageResponse;
import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.CalendarResponses.DayLabelRequest;
import com.planner.calendar.CalendarResponses.DayLabelResponse;
import com.planner.calendar.CalendarResponses.RestoreRequest;
import com.planner.calendar.CalendarResponses.ScheduleRequest;
import com.planner.calendar.CalendarResponses.ScheduleResponse;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.common.Letters;

import jakarta.servlet.http.HttpServletRequest;

// 내 캘린더 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 모든 메서드는 회원 번호를 세션에서 꺼내고, 그 회원의 줄만 읽고 고친다.
// 여기서는 입력을 검사하고 답을 만들기만 한다. DB 를 바꾸는 실제 일(잠금 포함)은 CalendarService 가 한다
@RestController
public class CalendarController {

    // 판 번호 없이 온 고치기·지우기 (판 번호를 보내기 전의 화면이 열려 있는 경우)
    private static final String OLD_SCREEN = "화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.";

    private final CalendarService calendarService;

    public CalendarController(CalendarService calendarService) {
        this.calendarService = calendarService;
    }

    // 한 달 치 내 캘린더. 예: GET /api/calendar?month=2026-12
    @GetMapping("/api/calendar")
    public ResponseEntity<?> month(@RequestParam(required = false) String month, HttpServletRequest httpRequest) {
        YearMonth yearMonth = DateTexts.parseMonth(month);
        if (yearMonth == null) {
            return badRequest("month 는 2026-12 같은 모양이어야 합니다.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        return ResponseEntity.ok(calendarService.month(userId, yearMonth));
    }

    // 날짜에 라벨 붙이기 (이미 있으면 바꾸기). 예: PUT /api/day-labels/2026-12-09 {"labelId":5,"previousLabelId":0}
    // previousLabelId = 화면이 그 날짜에 보던 라벨 (없었으면 0). 그사이 다른 화면에서 바뀌었으면 409, 보내지 않은 예전 화면은 400
    @PutMapping("/api/day-labels/{date}")
    public ResponseEntity<?> setDayLabel(@PathVariable String date, @RequestBody DayLabelRequest request,
            HttpServletRequest httpRequest) {
        LocalDate labelDate = DateTexts.parseDate(date);
        if (labelDate == null) {
            return badRequest("날짜가 올바르지 않습니다.");
        }
        if (request == null || request.labelId() == null) {
            return badRequest("라벨을 다시 골라 주세요.");
        }
        if (request.previousLabelId() == null) {
            return badRequest(OLD_SCREEN);
        }
        Long userId = LoginSession.getUserId(httpRequest);

        DayLabel dayLabel;
        try {
            dayLabel = calendarService.setDayLabel(userId, labelDate, request.labelId(), request.previousLabelId());
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        } catch (DataIntegrityViolationException e) {
            // 같은 날짜에 줄이 두 개 생기려 한 경우 (회원 줄 잠금으로 차례로 처리하므로 거의 없지만, DB 약속이 마지막으로 막는다)
            return ResponseEntity.status(HttpStatus.CONFLICT).body(new MessageResponse("잠시 후 다시 눌러 주세요."));
        }
        // 내 라벨이 아니거나, 그사이 설정에서 지워진 라벨이면 null 이다
        if (dayLabel == null) {
            return badRequest("라벨을 다시 골라 주세요.");
        }
        return ResponseEntity.ok(DayLabelResponse.from(dayLabel));
    }

    // 날짜의 라벨 지우기. 화면이 그 날짜에 보던 라벨 번호를 같이 보낸다. 예: DELETE /api/day-labels/2026-12-09?labelId=5
    // 지금 붙은 라벨이 그것과 다르면(다른 화면에서 바꿈) 떼지 않고 409, 보내지 않은 예전 화면은 400
    @DeleteMapping("/api/day-labels/{date}")
    public ResponseEntity<?> clearDayLabel(@PathVariable String date, @RequestParam(required = false) Long labelId,
            HttpServletRequest httpRequest) {
        LocalDate labelDate = DateTexts.parseDate(date);
        if (labelDate == null) {
            return badRequest("날짜가 올바르지 않습니다.");
        }
        if (labelId == null) {
            return badRequest(OLD_SCREEN);
        }
        try {
            calendarService.clearDayLabel(LoginSession.getUserId(httpRequest), labelDate, labelId);
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        }
        return ResponseEntity.noContent().build();
    }

    // 일정 만들기. "나만 보기"를 보내지 않으면 팀원에게 공유하는 일정이다.
    // requestId(요청 번호)를 같이 보내면, 같은 번호로 먼저 만든 일정이 있을 때 새로 만들지 않고 그 일정을 200 으로 돌려준다.
    // 새로 만들었으면 201 이다 (독립 리뷰 C3: 답을 못 받고 다시 누르면 같은 일정이 두 개 생겼다)
    @PostMapping("/api/schedules")
    public ResponseEntity<?> createSchedule(@RequestBody ScheduleRequest request, HttpServletRequest httpRequest) {
        String error = validate(request);
        if (error == null && request.requestId() != null && !isRequestId(request.requestId())) {
            error = "화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.";
        }
        if (error != null) {
            return badRequest(error);
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            CalendarService.Created result = calendarService.createSchedule(userId,
                    inputOf(request, Boolean.TRUE.equals(request.privateToMe())), request.requestId());
            HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
            return ResponseEntity.status(status).body(ScheduleResponse.from(result.schedule()));
        } catch (CalendarRuleException e) {
            // 알릴 시각이 이미 지남, 하루 50개 (400)
            return ruleBroken(e);
        } catch (DataIntegrityViolationException e) {
            // 같은 요청 번호가 거의 같은 순간에 두 번 와서 DB 의 "한 번호 한 줄" 약속에 걸린 경우 (회원 줄 잠금이 있어 거의 없다).
            // 먼저 만든 일정을 찾아서 돌려준다. 요청 번호가 없는데 걸렸으면 다른 까닭이므로 그대로 던진다 (500, 로그에 남음)
            Schedule earlier = request.requestId() == null ? null : calendarService.findByRequestId(userId, request.requestId());
            if (earlier == null) {
                throw e;
            }
            return ResponseEntity.ok(ScheduleResponse.from(earlier));
        }
    }

    // 요청 번호 모양: 영문·숫자·- 만, 1~64자 (화면은 crypto.randomUUID() 의 36자를 보낸다)
    private static boolean isRequestId(String text) {
        return text.length() <= Schedule.REQUEST_ID_MAX && text.matches("[A-Za-z0-9-]+");
    }

    // 일정 고치기. 화면이 받은 판 번호(revision)와 "나만 보기"를 꼭 같이 보내야 한다.
    // 내 일정이 아니면 없는 것처럼 404, 그사이 다른 화면에서 바뀌었으면 409 (code: SCHEDULE_CHANGED)
    @PutMapping("/api/schedules/{id}")
    public ResponseEntity<?> updateSchedule(@PathVariable Long id, @RequestBody ScheduleRequest request,
            HttpServletRequest httpRequest) {
        String error = validate(request);
        if (error == null && request.revision() == null) {
            error = OLD_SCREEN;
        }
        if (error == null && request.privateToMe() == null) {
            error = "나만 보기를 켤지 끌지 다시 골라 주세요.";
        }
        if (error != null) {
            return badRequest(error);
        }
        try {
            Schedule updated = calendarService.updateSchedule(LoginSession.getUserId(httpRequest), id,
                    request.revision(), inputOf(request, request.privateToMe()));
            return ResponseEntity.ok(ScheduleResponse.from(updated));
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        }
    }

    // 일정 지우기. 화면이 받은 판 번호를 같이 보낸다. 예: DELETE /api/schedules/12?revision=3
    // 내 일정이 아니면 없는 것처럼 404, 그사이 다른 화면에서 바뀌었으면 409
    @DeleteMapping("/api/schedules/{id}")
    public ResponseEntity<?> deleteSchedule(@PathVariable Long id, @RequestParam(required = false) Long revision,
            HttpServletRequest httpRequest) {
        if (revision == null) {
            return badRequest(OLD_SCREEN);
        }
        try {
            calendarService.deleteSchedule(LoginSession.getUserId(httpRequest), id, revision);
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        }
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/schedules/search")
    public ResponseEntity<?> search(@RequestParam(required = false) String q, HttpServletRequest httpRequest) {
        String query = cleanOptional(q);
        if (query == null || !Letters.hasVisible(query) || Letters.count(query) > Schedule.MEMO_MAX) {
            return badRequest("검색어를 1~500자로 입력해 주세요.");
        }
        return ResponseEntity.ok(calendarService.search(LoginSession.getUserId(httpRequest), query));
    }

    @PostMapping("/api/schedules/restore")
    public ResponseEntity<?> restore(@RequestBody RestoreRequest request, HttpServletRequest httpRequest) {
        LocalDate date = DateTexts.parseDate(request.date());
        if (date == null) {
            return badRequest("날짜가 올바르지 않습니다.");
        }
        try {
            Schedule restored = calendarService.restoreSchedule(LoginSession.getUserId(httpRequest), date);
            return ResponseEntity.ok(ScheduleResponse.from(restored));
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        }
    }

    private static String cleanOptional(String value) {
        return value == null ? null : Letters.clean(value);
    }

    // 일정 입력값 검사. 문제가 있으면 안내 문장을, 없으면 null 을 돌려준다
    private String validate(ScheduleRequest request) {
        if (request == null || DateTexts.parseDate(request.date()) == null) {
            return "날짜가 올바르지 않습니다.";
        }
        if (request.memo() != null && Letters.count(Letters.clean(request.memo())) > Schedule.MEMO_MAX) {
            return "메모는 500자 이하여야 합니다.";
        }
        if (request.location() != null && Letters.count(Letters.clean(request.location())) > Schedule.LOCATION_MAX) {
            return "장소는 100자 이하여야 합니다.";
        }
        if (!request.allDay()) {
            String error = validateTimes(request);
            if (error != null) {
                return error;
            }
        }
        if (request.title() == null || !Letters.hasVisible(Letters.clean(request.title()))) {
            return "일정 제목을 입력해 주세요.";
        }
        if (Letters.count(Letters.clean(request.title())) > 50) {
            return "일정 제목은 50자 이하여야 합니다.";
        }
        return null;
    }

    private String validateTimes(ScheduleRequest request) {
        if (request.startTime() == null || request.startTime().isBlank()) {
            return "시작 시각을 입력해 주세요.";
        }
        LocalTime start = DateTexts.parseTime(request.startTime());
        if (start == null) {
            return "시작 시각이 올바르지 않습니다. (00:00 ~ 23:59)";
        }
        boolean hasEnd = request.endTime() != null && !request.endTime().isBlank();
        if (hasEnd) {
            LocalTime end = DateTexts.parseTime(request.endTime());
            if (end == null) {
                return "끝나는 시각이 올바르지 않습니다. (00:00 ~ 23:59)";
            }
            // 끝나는 시각이 시작보다 이르면 다음 날로 본다 (예: 나이트 근무 22:00 ~ 07:00)
            if (end.equals(start)) {
                return "끝나는 시각은 시작 시각과 달라야 합니다.";
            }
        }
        // 알림은 비워 두거나(알림 없음) 정해 둔 값 중 하나여야 한다
        if (request.remindMinutes() != null && !Schedule.REMIND_CHOICES.contains(request.remindMinutes())) {
            return "알림 시각을 다시 골라 주세요.";
        }
        return null;
    }

    // 검사를 통과한 글자 값을 날짜·시각 값으로 바꾼다
    private ScheduleInput inputOf(ScheduleRequest request, boolean privateToMe) {
        return new ScheduleInput(DateTexts.parseDate(request.date()), DateTexts.parseTime(request.startTime()),
                endTimeOf(request), Letters.clean(request.title()), request.remindMinutes(), privateToMe,
                request.allDay(), cleanOptional(request.memo()), cleanOptional(request.location()));
    }

    // 끝나는 시각이 비어 있으면 null
    private LocalTime endTimeOf(ScheduleRequest request) {
        if (request.endTime() == null || request.endTime().isBlank()) {
            return null;
        }
        return DateTexts.parseTime(request.endTime());
    }

    private ResponseEntity<MessageResponse> badRequest(String message) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(message));
    }

    // 일정 규칙에 걸렸을 때의 답. code 가 있으면 같이 보낸다 (예: {"message":"...","code":"SCHEDULE_CHANGED"})
    private ResponseEntity<?> ruleBroken(CalendarRuleException e) {
        if (e.getCode() == null) {
            return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
        }
        return ResponseEntity.status(e.getStatus()).body(new CodeMessageResponse(e.getMessage(), e.getCode()));
    }

}
