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
import com.planner.calendar.CalendarResponses.CompletionRequest;
import com.planner.calendar.CalendarResponses.DayLabelRequest;
import com.planner.calendar.CalendarResponses.DayLabelResponse;
import com.planner.calendar.CalendarResponses.ScheduleRequest;
import com.planner.calendar.CalendarResponses.ScheduleResponse;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.common.Letters;
import com.planner.common.InvalidField;
import com.planner.calendar.repeat.RepeatService;

import jakarta.servlet.http.HttpServletRequest;

@RestController
public class CalendarController {

    private static final String OLD_SCREEN = "화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.";

    private final CalendarService calendarService;

    private final RepeatService repeatService;

    private final CalendarSync sync;

    public CalendarController(CalendarService calendarService, RepeatService repeatService, CalendarSync sync) {
        this.sync = sync;
        this.calendarService = calendarService;
        this.repeatService = repeatService;
    }

    @GetMapping("/api/calendar")
    public ResponseEntity<?> month(@RequestParam(required = false) String month,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
            HttpServletRequest httpRequest) {
        YearMonth yearMonth = DateTexts.parseMonth(month);
        if (yearMonth == null) {
            return badRequest("month 는 2026-12 같은 모양이어야 합니다.");
        }
        if (cursor != null && (page != null || size != null)) {
            return badRequest("증분 조회(cursor)와 페이지 나누기는 함께 쓸 수 없습니다.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            var data = calendarService.month(userId, yearMonth, page, size);
            return ResponseEntity.ok(cursor == null ? data : sync.changes(userId, yearMonth, cursor, data));
        } catch (CalendarRuleException e) {
            return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
        }
    }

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
            dayLabel = calendarService.setDayLabel(userId, labelDate, request);
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        } catch (DataIntegrityViolationException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(new MessageResponse("잠시 후 다시 눌러 주세요."));
        }
        if (dayLabel == null) {
            return badRequest("라벨을 다시 골라 주세요.");
        }
        return ResponseEntity.ok(DayLabelResponse.from(dayLabel));
    }

    @DeleteMapping("/api/day-labels/{date}")
    public ResponseEntity<?> clearDayLabel(@PathVariable String date, @RequestParam(required = false) Long labelId,
            @RequestParam(required = false) String previousCustomRevision, HttpServletRequest httpRequest) {
        LocalDate labelDate = DateTexts.parseDate(date);
        if (labelDate == null) {
            return badRequest("날짜가 올바르지 않습니다.");
        }
        if (labelId == null) {
            return badRequest(OLD_SCREEN);
        }
        try {
            calendarService.clearDayLabel(LoginSession.getUserId(httpRequest), labelDate, labelId,
                    previousCustomRevision);
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping({ "/api/schedules", "/api/schedules/range" })
    public ResponseEntity<?> createSchedule(@RequestBody ScheduleRequest request, HttpServletRequest httpRequest) {
        validate(request);
        if (request.requestId() != null && !isRequestId(request.requestId())) {
            throw new InvalidField("requestId", OLD_SCREEN);
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            CalendarService.Created result = calendarService.createSchedule(userId,
                    inputOf(request, Boolean.TRUE.equals(request.privateToMe())), request.requestId(),
                    Boolean.TRUE.equals(request.preventDuplicate()));
            HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
            return ResponseEntity.status(status).body(ScheduleResponse.from(result.schedule()));
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        } catch (DataIntegrityViolationException e) {
            Schedule earlier = request.requestId() == null ? null : calendarService.findByRequestId(userId, request.requestId());
            if (earlier == null) {
                throw e;
            }
            return ResponseEntity.ok(ScheduleResponse.from(earlier));
        }
    }

    public record NewSeries(ScheduleRequest schedule, RepeatService.Registration repeat) {}

    @PostMapping("/api/schedules/series")
    public ResponseEntity<?> createSeries(@RequestBody NewSeries body, HttpServletRequest httpRequest) {
        ScheduleRequest request = body.schedule();
        validate(request);
        if (request.privateToMe() == null || request.endDate() == null) return badRequest(OLD_SCREEN);
        try {
            var result = repeatService.register(LoginSession.getUserId(httpRequest),
                    inputOf(request, request.privateToMe()), request.requestId(), body.repeat());
            return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                    .body(ScheduleResponse.from(result.schedule(), true));
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        }
    }

    private static boolean isRequestId(String text) {
        return text.length() <= Schedule.REQUEST_ID_MAX && text.matches("[A-Za-z0-9-]+");
    }

    @PutMapping({ "/api/schedules/{id}", "/api/schedules/range/{id}" })
    public ResponseEntity<?> updateSchedule(@PathVariable Long id, @RequestBody ScheduleRequest request,
            HttpServletRequest httpRequest) {
        validate(request);
        if (request.revision() == null) {
            throw new InvalidField("revision", OLD_SCREEN);
        }
        if (request.privateToMe() == null) {
            throw new InvalidField("privateToMe", "나만 보기를 켤지 끌지 다시 골라 주세요.");
        }
        try {
            Schedule updated = calendarService.updateSchedule(LoginSession.getUserId(httpRequest), id,
                    request.revision(), inputOf(request, request.privateToMe()));
            return ResponseEntity.ok(ScheduleResponse.from(updated));
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        }
    }

    // completeSchedule: 일정 완료하기와 완료 취소하기
    // 예: PUT /api/schedules/12/completion {"completed":true,"revision":3}
    // 처음 완료할 때 스푼을 주고, 받은 스푼과 지금 현황을 함께 돌려줘요.
    @PutMapping("/api/schedules/{id}/completion")
    public ResponseEntity<?> completeSchedule(@PathVariable Long id, @RequestBody CompletionRequest request,
            HttpServletRequest httpRequest) {
        if (request.completed() == null || request.revision() == null) {
            return badRequest(OLD_SCREEN);
        }
        try {
            return ResponseEntity.ok(calendarService.completeSchedule(LoginSession.getUserId(httpRequest), id,
                    request.revision(), request.completed()));
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        }
    }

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

    public static void validate(ScheduleRequest request) {
        if (request == null || DateTexts.parseDate(request.date()) == null) {
            throw new InvalidField("date", "날짜가 올바르지 않습니다.");
        }
        if (request.endDate() != null && DateTexts.parseDate(request.endDate()) == null) {
            throw new InvalidField("endDate", "종료 날짜가 올바르지 않습니다.");
        }
        if (request.startTime() == null || request.startTime().isBlank()) {
            throw new InvalidField("startTime", "시작 시각을 입력해 주세요.");
        }
        if (DateTexts.parseTime(request.startTime()) == null) {
            throw new InvalidField("startTime", "시작 시각이 올바르지 않습니다. (00:00 ~ 23:59)");
        }
        boolean hasEnd = request.endTime() != null && !request.endTime().isBlank();
        if (hasEnd && DateTexts.parseTime(request.endTime()) == null) {
            throw new InvalidField("endTime", "끝나는 시각이 올바르지 않습니다. (00:00 ~ 23:59)");
        }
        if (request.title() == null || !Letters.hasVisible(Letters.clean(request.title()))) {
            throw new InvalidField("title", "일정 제목을 입력해 주세요.");
        }
        if (Letters.count(Letters.clean(request.title())) > 50) {
            throw new InvalidField("title", "일정 제목은 50자 이하여야 합니다.");
        }
        if (request.remindMinutes() != null && !Schedule.REMIND_CHOICES.contains(request.remindMinutes())) {
            throw new InvalidField("remindMinutes", "알림 시각을 다시 골라 주세요.");
        }
    }

    public static ScheduleInput inputOf(ScheduleRequest request, boolean privateToMe) {
        return new ScheduleInput(DateTexts.parseDate(request.date()), DateTexts.parseDate(request.endDate()),
                DateTexts.parseTime(request.startTime()),
                endTimeOf(request), Letters.clean(request.title()), request.remindMinutes(), privateToMe, request.details(),
                request.occurrenceLabel());
    }

    public static LocalTime endTimeOf(ScheduleRequest request) {
        if (request.endTime() == null || request.endTime().isBlank()) {
            return null;
        }
        return DateTexts.parseTime(request.endTime());
    }

    private ResponseEntity<MessageResponse> badRequest(String message) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(message));
    }

    private ResponseEntity<?> ruleBroken(CalendarRuleException e) {
        if (e.getCode() == null) {
            return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
        }
        return ResponseEntity.status(e.getStatus()).body(new CodeMessageResponse(e.getMessage(), e.getCode()));
    }

}
