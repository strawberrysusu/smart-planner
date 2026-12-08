package com.planner.calendar;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.CalendarResponses.DayLabelRequest;
import com.planner.calendar.CalendarResponses.DayLabelResponse;
import com.planner.calendar.CalendarResponses.MonthResponse;
import com.planner.calendar.CalendarResponses.ScheduleRequest;
import com.planner.calendar.CalendarResponses.ScheduleResponse;
import com.planner.label.Label;
import com.planner.label.LabelRepository;
import com.planner.label.LabelResponse;

import jakarta.servlet.http.HttpServletRequest;

// 내 캘린더 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 모든 메서드는 회원 번호를 세션에서 꺼내고, 그 회원의 줄만 읽고 고친다
@RestController
public class CalendarController {

    private final LabelRepository labelRepository;
    private final DayLabelRepository dayLabelRepository;
    private final ScheduleRepository scheduleRepository;

    public CalendarController(LabelRepository labelRepository, DayLabelRepository dayLabelRepository,
            ScheduleRepository scheduleRepository) {
        this.labelRepository = labelRepository;
        this.dayLabelRepository = dayLabelRepository;
        this.scheduleRepository = scheduleRepository;
    }

    // 한 달 치 내 캘린더. 예: GET /api/calendar?month=2026-12
    @GetMapping("/api/calendar")
    public ResponseEntity<?> month(@RequestParam(required = false) String month, HttpServletRequest httpRequest) {
        YearMonth yearMonth = DateTexts.parseMonth(month);
        if (yearMonth == null) {
            return badRequest("month 는 2026-12 같은 모양이어야 합니다.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        LocalDate start = yearMonth.atDay(1);
        LocalDate end = yearMonth.atEndOfMonth();

        List<LabelResponse> labels = new ArrayList<>();
        for (Label label : labelRepository.findByUserIdOrderBySortOrderAsc(userId)) {
            labels.add(LabelResponse.from(label));
        }
        List<DayLabelResponse> dayLabels = new ArrayList<>();
        for (DayLabel dayLabel : dayLabelRepository.findByUserIdAndLabelDateBetween(userId, start, end)) {
            dayLabels.add(DayLabelResponse.from(dayLabel));
        }
        List<ScheduleResponse> schedules = new ArrayList<>();
        for (Schedule schedule : scheduleRepository
                .findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(userId, start, end)) {
            schedules.add(ScheduleResponse.from(schedule));
        }

        return ResponseEntity.ok(new MonthResponse(yearMonth.toString(), labels, dayLabels, schedules));
    }

    // 날짜에 라벨 붙이기 (이미 있으면 바꾸기). 예: PUT /api/day-labels/2026-12-09
    @PutMapping("/api/day-labels/{date}")
    public ResponseEntity<?> setDayLabel(@PathVariable String date, @RequestBody DayLabelRequest request,
            HttpServletRequest httpRequest) {
        LocalDate labelDate = DateTexts.parseDate(date);
        if (labelDate == null) {
            return badRequest("날짜가 올바르지 않습니다.");
        }
        Long userId = LoginSession.getUserId(httpRequest);

        // 내 라벨이 맞는지 확인한다. 남의 라벨 번호를 보내면 여기서 막힌다
        if (request == null || request.labelId() == null
                || labelRepository.findByIdAndUserId(request.labelId(), userId).isEmpty()) {
            return badRequest("라벨을 다시 골라 주세요.");
        }

        Optional<DayLabel> found = dayLabelRepository.findByUserIdAndLabelDate(userId, labelDate);
        DayLabel dayLabel;
        if (found.isPresent()) {
            dayLabel = found.get();
            dayLabel.changeLabel(request.labelId());
        } else {
            dayLabel = new DayLabel(userId, labelDate, request.labelId());
        }

        try {
            dayLabel = dayLabelRepository.save(dayLabel);
        } catch (DataIntegrityViolationException e) {
            // 같은 날짜를 아주 빠르게 두 번 눌러 줄이 동시에 생기려 한 경우
            return ResponseEntity.status(HttpStatus.CONFLICT).body(new MessageResponse("잠시 후 다시 눌러 주세요."));
        }
        return ResponseEntity.ok(DayLabelResponse.from(dayLabel));
    }

    // 날짜의 라벨 지우기. 예: DELETE /api/day-labels/2026-12-09
    @DeleteMapping("/api/day-labels/{date}")
    public ResponseEntity<?> clearDayLabel(@PathVariable String date, HttpServletRequest httpRequest) {
        LocalDate labelDate = DateTexts.parseDate(date);
        if (labelDate == null) {
            return badRequest("날짜가 올바르지 않습니다.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        dayLabelRepository.findByUserIdAndLabelDate(userId, labelDate).ifPresent(dayLabelRepository::delete);
        return ResponseEntity.noContent().build();
    }

    // 일정 만들기
    @PostMapping("/api/schedules")
    public ResponseEntity<?> createSchedule(@RequestBody ScheduleRequest request, HttpServletRequest httpRequest) {
        String error = validate(request);
        if (error != null) {
            return badRequest(error);
        }
        Long userId = LoginSession.getUserId(httpRequest);
        Schedule schedule = new Schedule(userId, DateTexts.parseDate(request.date()),
                DateTexts.parseTime(request.startTime()), endTimeOf(request), request.title().trim(),
                request.remindMinutes());
        schedule = scheduleRepository.save(schedule);
        return ResponseEntity.status(HttpStatus.CREATED).body(ScheduleResponse.from(schedule));
    }

    // 일정 고치기. 내 일정이 아니면 없는 것처럼 404 로 답한다
    @PutMapping("/api/schedules/{id}")
    public ResponseEntity<?> updateSchedule(@PathVariable Long id, @RequestBody ScheduleRequest request,
            HttpServletRequest httpRequest) {
        String error = validate(request);
        if (error != null) {
            return badRequest(error);
        }
        Long userId = LoginSession.getUserId(httpRequest);
        Optional<Schedule> found = scheduleRepository.findByIdAndUserId(id, userId);
        if (found.isEmpty()) {
            return notFound();
        }
        Schedule schedule = found.get();
        schedule.update(DateTexts.parseDate(request.date()), DateTexts.parseTime(request.startTime()),
                endTimeOf(request), request.title().trim(), request.remindMinutes());
        schedule = scheduleRepository.save(schedule);
        return ResponseEntity.ok(ScheduleResponse.from(schedule));
    }

    // 일정 지우기. 내 일정이 아니면 없는 것처럼 404 로 답한다
    @DeleteMapping("/api/schedules/{id}")
    public ResponseEntity<?> deleteSchedule(@PathVariable Long id, HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        Optional<Schedule> found = scheduleRepository.findByIdAndUserId(id, userId);
        if (found.isEmpty()) {
            return notFound();
        }
        scheduleRepository.delete(found.get());
        return ResponseEntity.noContent().build();
    }

    // 일정 입력값 검사. 문제가 있으면 안내 문장을, 없으면 null 을 돌려준다
    private String validate(ScheduleRequest request) {
        if (request == null || DateTexts.parseDate(request.date()) == null) {
            return "날짜가 올바르지 않습니다.";
        }
        LocalTime start = DateTexts.parseTime(request.startTime());
        if (start == null) {
            return "시작 시각을 입력해 주세요.";
        }
        boolean hasEnd = request.endTime() != null && !request.endTime().isBlank();
        if (hasEnd) {
            LocalTime end = DateTexts.parseTime(request.endTime());
            if (end == null) {
                return "끝나는 시각이 올바르지 않습니다.";
            }
            // 끝나는 시각이 시작보다 이르면 다음 날로 본다 (예: 나이트 근무 22:00 ~ 07:00)
            if (end.equals(start)) {
                return "끝나는 시각은 시작 시각과 달라야 합니다.";
            }
        }
        if (request.title() == null || request.title().isBlank()) {
            return "일정 제목을 입력해 주세요.";
        }
        if (request.title().trim().length() > 50) {
            return "일정 제목은 50자 이하여야 합니다.";
        }
        // 알림은 비워 두거나(알림 없음) 정해 둔 값 중 하나여야 한다
        if (request.remindMinutes() != null && !Schedule.REMIND_CHOICES.contains(request.remindMinutes())) {
            return "알림 시각을 다시 골라 주세요.";
        }
        return null;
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

    private ResponseEntity<MessageResponse> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new MessageResponse("일정을 찾을 수 없습니다."));
    }

}
