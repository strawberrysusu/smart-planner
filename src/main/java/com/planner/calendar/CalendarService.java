package com.planner.calendar;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.calendar.CalendarResponses.DayLabelResponse;
import com.planner.calendar.CalendarResponses.MonthResponse;
import com.planner.calendar.CalendarResponses.ScheduleResponse;
import com.planner.label.Label;
import com.planner.label.LabelRepository;
import com.planner.label.LabelResponse;
import com.planner.user.UserRepository;

// 내 캘린더의 실제 일: 한 달 읽기, 날짜 라벨 붙이기·떼기, 일정 만들기·고치기·지우기.
// CalendarController 는 입력 검사와 답만 하고, DB 를 바꾸는 일은 여기서 한 트랜잭션(@Transactional) 안에서 한다.
//
// 같은 줄을 거의 동시에 바꾸는 요청이 와도 하나씩 차례로 처리되게 먼저 잠근다
// - 날짜 라벨 붙이기·떼기: 회원 줄을 잠근다. 라벨 지우기(LabelService.delete)도 같은 회원 줄을 잠그므로,
//   "라벨이 내 것인지 확인한 뒤 저장하기 전에 그 라벨이 지워져서, 지워진 라벨을 가리키는 날짜가 남는" 일이 없다
// - 일정 고치기·지우기: 그 일정 줄을 잠근다. 알림 작업이 같은 줄에 "처리했다"는 표시를 남기는 일과 차례로 처리되어,
//   고치기가 그 표시를 옛 값으로 덮어써서 같은 알림이 두 번 가는 일이 없다.
//   잠근 뒤에는 화면이 받은 판 번호(revision)와 지금 판 번호를 비교해서, 낡은 화면의 저장을 막는다 (독립 리뷰 B2·C1·D1·E1)
// - 일정 넣기와 고치기는 그 전에 회원 줄을 먼저 잠근다 (하루 50개 제한을 같은 회원의 동시 요청이 같이 넘지 못하게).
//   잠그는 순서는 언제나 회원 줄 → 일정 줄이다. 거꾸로 잠그는 곳이 없어서 서로 기다리다 멈추지 않는다
@Service
public class CalendarService {

    private final UserRepository userRepository;
    private final LabelRepository labelRepository;
    private final DayLabelRepository dayLabelRepository;
    private final ScheduleRepository scheduleRepository;
    // 알릴 시각이 이미 지났는지 볼 때 쓰는 시계 (한국 시간)
    private final Clock clock;

    public CalendarService(UserRepository userRepository, LabelRepository labelRepository,
            DayLabelRepository dayLabelRepository, ScheduleRepository scheduleRepository, Clock clock) {
        this.userRepository = userRepository;
        this.labelRepository = labelRepository;
        this.dayLabelRepository = dayLabelRepository;
        this.scheduleRepository = scheduleRepository;
        this.clock = clock;
    }

    // 일정을 만들거나 고칠 때 쓰는 값 (컨트롤러가 검사하고 글자를 날짜·시각으로 바꾼 뒤)
    public record ScheduleInput(LocalDate date, LocalDate endDate, LocalTime startTime, LocalTime endTime, String title,
            Integer remindMinutes, boolean privateToMe, Schedule.Details details) {
        public ScheduleInput(LocalDate date, LocalDate endDate, LocalTime startTime, LocalTime endTime, String title,
                Integer remindMinutes, boolean privateToMe) {
            this(date, endDate, startTime, endTime, title, remindMinutes, privateToMe, null);
        }
        public ScheduleInput(LocalDate date, LocalTime startTime, LocalTime endTime, String title,
                Integer remindMinutes, boolean privateToMe) {
            this(date, null, startTime, endTime, title, remindMinutes, privateToMe);
        }
    }

    // 한 달 치 내 캘린더: 내 라벨 목록, 그 달의 날짜 라벨, 그 달의 일정.
    // 일정은 시작한 달에 관계없이 이달과 겹치면 원본 한 건을 보낸다.
    @Transactional(readOnly = true)
    public MonthResponse month(Long userId, YearMonth yearMonth) {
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
        List<Schedule> rows = scheduleRepository.findForMonth(List.of(userId), start, end);
        for (Schedule schedule : rows) {
            schedules.add(ScheduleResponse.from(schedule));
        }
        for (DayLabel origin : scheduleRepository.originLabelsForMonth(rows, userId, start)) {
            dayLabels.add(DayLabelResponse.from(origin));
        }
        return new MonthResponse(yearMonth.toString(), labels, dayLabels, schedules);
    }

    // 다음 날 새벽까지 이어지는 일정인지: 끝나는 시각이 시작보다 이르다 (나이트 근무 22:00 ~ 07:00).
    // 0시 정각에 끝나는 일정(23:00 ~ 00:00)은 그날 밤에 끝나므로 다음 날로 넘어가지 않는다. 끝나는 시각이 없어도 넘어가지 않는다.
    // 화면의 dates.ts endsNextDay 와 같은 규칙이다 (둘이 같아야 한다). 팀 캘린더도 같은 규칙을 쓸 수 있게 열어 둔다
    public static boolean endsNextDay(Schedule schedule) {
        LocalTime endTime = schedule.getEndTime();
        return endTime != null && !endTime.equals(LocalTime.MIDNIGHT) && endTime.isBefore(schedule.getStartTime());
    }

    // 날짜에 라벨을 붙인다 (이미 있으면 바꾼다). 내 라벨이 아니거나 그사이 지워졌으면 null.
    // previousLabelId = 화면이 그 날짜에 보던 라벨 번호 (없었으면 0). 지금 붙은 라벨이 그것과 다르면, 다른 화면에서 그사이
    // 바꾼 것을 모르고 덮어쓰게 되므로 아무것도 바꾸지 않고 409 (Codex 3차 8번). 회원 줄을 잠근 뒤 비교한다.
    // 이미 원하는 라벨이 붙어 있으면(다른 화면이 먼저 같은 일을 함) 그대로 성공이다.
    // previousLabelId 가 null 이면 비교하지 않는다 (서버 안의 자동 테스트만 쓴다. 화면의 요청은 컨트롤러가 꼭 받게 한다)
    @Transactional
    public DayLabel setDayLabel(Long userId, LocalDate date, Long labelId, Long previousLabelId) {
        lockUser(userId);
        // 내 라벨이 맞는지 확인한다. 남의 라벨 번호나 방금 지워진 라벨 번호면 여기서 막힌다
        if (labelRepository.findByIdAndUserId(labelId, userId).isEmpty()) {
            return null;
        }
        Optional<DayLabel> found = dayLabelRepository.findByUserIdAndLabelDate(userId, date);
        long now = found.map(DayLabel::getLabelId).orElse(0L);
        if (now == labelId) {
            return found.get();
        }
        if (previousLabelId != null && now != previousLabelId) {
            throw dayLabelChanged();
        }
        if (found.isPresent()) {
            DayLabel dayLabel = found.get();
            dayLabel.changeLabel(labelId);
            return dayLabel;
        }
        return dayLabelRepository.save(new DayLabel(userId, date, labelId));
    }

    // 화면이 본 라벨을 비교하지 않고 붙인다 (서버 안의 자동 테스트만 쓴다).
    // 같은 클래스 안에서 부르면 위 메서드의 @Transactional 이 걸리지 않으므로 여기에도 붙인다
    @Transactional
    public DayLabel setDayLabel(Long userId, LocalDate date, Long labelId) {
        return setDayLabel(userId, date, labelId, null);
    }

    // 날짜의 라벨을 뗀다. shownLabelId = 화면이 그 날짜에 보던 라벨 번호.
    // 이미 없으면 아무것도 하지 않는다. 지금 붙은 라벨이 화면이 본 것과 다르면(다른 화면에서 바꿈) 그 라벨을 떼지 않고 409
    @Transactional
    public void clearDayLabel(Long userId, LocalDate date, long shownLabelId) {
        lockUser(userId);
        Optional<DayLabel> found = dayLabelRepository.findByUserIdAndLabelDate(userId, date);
        if (found.isEmpty()) {
            return;
        }
        if (found.get().getLabelId() != shownLabelId) {
            throw dayLabelChanged();
        }
        dayLabelRepository.delete(found.get());
    }

    private static CalendarRuleException dayLabelChanged() {
        return new CalendarRuleException(HttpStatus.CONFLICT,
                "다른 화면에서 이 날짜의 라벨이 바뀌었어요. 아무것도 바꾸지 않았으니, 새로 불러온 라벨을 확인한 뒤 다시 눌러 주세요.",
                CalendarRuleException.DAY_LABEL_CHANGED);
    }

    // 일정 만들기의 결과. created = 이번에 새로 만들었는지 (false = 같은 요청 번호로 먼저 만든 일정을 돌려줌)
    public record Created(Schedule schedule, boolean created) {
    }

    // 일정을 만든다. 알림을 골랐는데 알릴 시각이 이미 지났으면 400 (아래 checkReminderNotPast).
    // 하루에 50개, 모두 합쳐 5000개를 넘으면 400 (독립 리뷰 F6: 끝없이 넣어 1GB 서버의 DB 를 채우는 일을 막는다).
    // 개수를 세기 전에 회원 줄을 잠근다. 같은 회원이 동시에 여러 개를 넣어도 차례로 세어서 제한을 같이 넘지 못한다.
    // requestId = 화면이 "일정 추가" 한 번마다 붙인 요청 번호 (없어도 된다). 이 회원이 같은 번호로 이미 만든 일정이 있으면
    // 새로 만들지 않고 그 일정을 돌려준다. 답을 못 받아 다시 눌러도 일정이 두 개 생기지 않는다 (독립 리뷰 C3).
    // 회원 줄을 잠근 뒤에 찾으므로, 같은 번호의 요청 두 개가 동시에 와도 뒤의 것은 앞의 것이 끝난 뒤에 찾아서 그 일정을 받는다
    @Transactional
    public Created createSchedule(Long userId, ScheduleInput input, String requestId) {
        checkPeriod(input, input.endDate());
        lockUser(userId);
        if (requestId != null) {
            Optional<Schedule> earlier = scheduleRepository.findByUserIdAndRequestId(userId, requestId);
            if (earlier.isPresent()) {
                return new Created(earlier.get(), false);
            }
        }
        checkReminderNotPast(Schedule.remindAtOf(input.date(), input.startTime(), input.remindMinutes()));
        checkRoomOn(userId, input.date());
        if (scheduleRepository.countByUserId(userId) >= Schedule.MAX_PER_USER) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST,
                    "일정은 모두 " + Schedule.MAX_PER_USER + "개까지 넣을 수 있어요. 지난 일정을 지운 뒤 넣어 주세요.");
        }
        Schedule fresh = new Schedule(userId, input.date(), input.endDate(), input.startTime(),
                input.endTime(), input.title(), input.remindMinutes(), input.privateToMe(), requestId);
        fresh.applyDetails(input.details());
        return new Created(scheduleRepository.save(fresh), true);
    }

    // 같은 요청 번호로 먼저 만든 일정 (DB 의 "한 번호 한 줄" 약속에 걸린 뒤 다시 찾을 때). 없으면 null
    public Schedule findByRequestId(Long userId, String requestId) {
        return scheduleRepository.findByUserIdAndRequestId(userId, requestId).orElse(null);
    }

    // 내 일정을 고친다. revision = 화면이 이 일정을 받았을 때의 판 번호.
    // 1. 일정 줄을 잠그고 읽는다. 내 일정이 아니면(남의 것이거나 이미 지워짐) 404
    // 2. 지금 판 번호가 화면이 받은 판 번호와 다르면 409. 다른 탭·다른 기기에서 그사이 고친 것이다.
    //    낡은 화면의 값(예: "나만 보기" 꺼짐)으로 덮어쓰면 그쪽에서 고친 것이 모르는 사이에 사라지므로 아무것도 바꾸지 않는다
    // 3. 같으면 고치고 판 번호를 1 올린다. 잠근 채로 비교하므로, 같은 판 번호로 두 화면이 동시에 저장해도 하나만 된다
    @Transactional
    public Schedule updateSchedule(Long userId, Long id, long revision, ScheduleInput input) {
        // 회원 줄 → 일정 줄 순서로 잠근다 (일정 넣기와 같은 순서. 다른 날짜로 옮길 때 그날의 개수를 차례로 세려고)
        lockUser(userId);
        Schedule schedule = lockMySchedule(userId, id, revision);
        LocalDate endDate = input.endDate();
        if (endDate == null && schedule.getEndDate() != null) {
            // 종료 날짜를 모르는 구버전 화면: 시작일을 옮겨도 기존 일수를 유지한다.
            long span = ChronoUnit.DAYS.between(schedule.getScheduleDate(), schedule.getEndDate());
            endDate = input.date().plusDays(span);
        }
        checkPeriod(input, endDate);
        // 알림이 새로 걸리는 고치기(알릴 시각이나 시작 시각이 바뀜)만 "이미 지난 시각"인지 본다.
        // 지난 일정의 제목만 고치는 것처럼 알림이 그대로면 검사하지 않는다
        if (schedule.wouldRearm(input.date(), input.startTime(), input.remindMinutes())) {
            checkReminderNotPast(Schedule.remindAtOf(input.date(), input.startTime(), input.remindMinutes()));
        }
        // 다른 날짜로 옮기면 그날에 자리가 있는지 본다
        if (!input.date().equals(schedule.getScheduleDate())) {
            checkRoomOn(userId, input.date());
        }
        schedule.applyDetails(input.details());
        schedule.update(input.date(), endDate, input.startTime(), input.endTime(), input.title(), input.remindMinutes(),
                input.privateToMe());
        // 바뀐 값은 이 메서드가 끝날 때(트랜잭션이 끝날 때) DB 에 저장된다
        return schedule;
    }

    private static void checkPeriod(ScheduleInput input, LocalDate endDate) {
        LocalTime end = input.endTime();
        if (endDate == null) {
            // 예전 방식: 시작보다 이른 시각은 다음 날, 같은 시각은 허용하지 않는다.
            if (input.startTime().equals(end)) {
                throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "끝나는 시각은 시작 시각과 달라야 합니다.");
            }
            return;
        }
        if (!DateTexts.isUsableYear(endDate.getYear())) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "종료 날짜가 올바르지 않습니다.");
        }
        long days = ChronoUnit.DAYS.between(input.date(), endDate);
        if (days < 0) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "종료 날짜는 시작 날짜보다 빠를 수 없습니다.");
        }
        if (days >= Schedule.MAX_RANGE_DAYS) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST,
                    "일정 기간은 시작일과 종료일을 포함해 최대 " + Schedule.MAX_RANGE_DAYS + "일입니다.");
        }
        if (days == 0 && end != null && !end.isAfter(input.startTime())) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "같은 날에는 끝나는 시각이 시작 시각보다 늦어야 합니다.");
        }
        if (days > 0 && end == null) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "여러 날 일정은 끝나는 시각을 입력해 주세요.");
        }
    }

    // 내 일정을 지운다. 고치기와 같은 순서로 확인한다 (없으면 404, 판 번호가 다르면 409)
    @Transactional
    public void deleteSchedule(Long userId, Long id, long revision) {
        lockUser(userId);
        lockMySchedule(userId, id, revision).moveToTrash(LocalDateTime.now(clock));
    }

    // 알릴 시각이 이미 지났으면 400. 예전에는 받아 두고 1분 알림 작업이 처리하게 했는데, 지난 시각의 알림이
    // 쌓이면(누가 일부러 많이 넣으면) 작업이 그것부터 처리하느라 다른 사람의 알림이 늦거나 빠졌다 (독립 리뷰 E3)
    private void checkReminderNotPast(LocalDateTime remindAt) {
        if (remindAt != null && remindAt.isBefore(LocalDateTime.now(clock))) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "알림 시각(" + remindAt.getMonthValue() + "월 "
                    + remindAt.getDayOfMonth() + "일 " + String.format("%02d:%02d", remindAt.getHour(), remindAt.getMinute())
                    + ")이 이미 지났어요. 알림을 더 짧게 고르거나 '알림 없음'으로 해 주세요.");
        }
    }

    // 그날 일정이 이미 50개면 400
    private void checkRoomOn(Long userId, LocalDate date) {
        if (scheduleRepository.countByUserIdAndScheduleDate(userId, date) >= Schedule.MAX_PER_DAY) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST,
                    "하루에 일정은 " + Schedule.MAX_PER_DAY + "개까지 넣을 수 있어요.");
        }
    }

    // 내 일정 줄을 잠그고 읽은 뒤 판 번호를 비교한다
    private Schedule lockMySchedule(Long userId, Long id, long revision) {
        Schedule schedule = scheduleRepository.findByIdAndUserIdForUpdate(id, userId)
                .orElseThrow(() -> new CalendarRuleException(HttpStatus.NOT_FOUND, "일정을 찾을 수 없습니다."));
        if (schedule.getRevision() != revision) {
            throw new CalendarRuleException(HttpStatus.CONFLICT,
                    "다른 화면에서 이 일정이 바뀌었어요. 아무것도 바꾸지 않았으니, 새로 불러온 내용을 확인한 뒤 다시 해 주세요.",
                    CalendarRuleException.SCHEDULE_CHANGED);
        }
        return schedule;
    }

    // 이 회원 줄을 잠근다. 이 트랜잭션이 끝날 때까지 같은 회원 줄을 잠그려는 다른 요청(라벨 지우기 등)은 기다린다
    private void lockUser(Long userId) {
        userRepository.findByIdForUpdate(userId).orElseThrow();
    }

}
