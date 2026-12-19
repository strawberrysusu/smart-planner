package com.planner.calendar;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.calendar.CalendarResponses.CompletionResponse;
import com.planner.activity.ActivityAction;
import com.planner.activity.ActivityCategory;
import com.planner.activity.ActivityService;
import com.planner.calendar.CalendarResponses.DayLabelRequest;
import com.planner.calendar.CalendarResponses.DayLabelResponse;
import com.planner.calendar.CalendarResponses.MonthResponse;
import com.planner.calendar.CalendarResponses.ScheduleResponse;
import com.planner.common.Letters;
import com.planner.label.Label;
import com.planner.label.LabelRepository;
import com.planner.label.LabelResponse;
import com.planner.spoon.SpoonPolicy;
import com.planner.spoon.SpoonService;
import com.planner.user.UserRepository;

//   잠그는 순서는 언제나 회원 줄 → 일정 줄이다. 거꾸로 잠그는 곳이 없어서 서로 기다리다 멈추지 않는다
@Service
public class CalendarService {

    private final UserRepository userRepository;
    private final LabelRepository labelRepository;
    private final DayLabelRepository dayLabelRepository;
    private final ScheduleRepository scheduleRepository;
    // 일정을 완료했을 때 스푼을 주는 담당
    private final SpoonService spoonService;
    private final ActivityService activity;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public CalendarService(UserRepository userRepository, LabelRepository labelRepository,
            DayLabelRepository dayLabelRepository, ScheduleRepository scheduleRepository, SpoonService spoonService,
            ActivityService activity,
            Clock clock, ApplicationEventPublisher events) {
        this.events = events;
        this.userRepository = userRepository;
        this.labelRepository = labelRepository;
        this.dayLabelRepository = dayLabelRepository;
        this.scheduleRepository = scheduleRepository;
        this.spoonService = spoonService;
        this.activity = activity;
        this.clock = clock;
    }

    public record ScheduleInput(LocalDate date, LocalDate endDate, LocalTime startTime, LocalTime endTime, String title,
            Integer remindMinutes, boolean privateToMe, Schedule.Details details, Schedule.OccurrenceLabel occurrenceLabel,
            Boolean allDay) {
        public ScheduleInput {
            allDay = Schedule.resolveAllDay(allDay, startTime, endTime);
            if (allDay) {
                startTime = LocalTime.MIDNIGHT;
                endTime = LocalTime.of(23, 59);
            }
        }

        // 라벨을 말하지 않은 모양. null 은 "라벨은 건드리지 않음"이라는 뜻이다
        public ScheduleInput(LocalDate date, LocalDate endDate, LocalTime startTime, LocalTime endTime, String title,
                Integer remindMinutes, boolean privateToMe, Schedule.Details details) {
            this(date, endDate, startTime, endTime, title, remindMinutes, privateToMe, details, null, null);
        }

        public ScheduleInput(LocalDate date, LocalDate endDate, LocalTime startTime, LocalTime endTime, String title,
                Integer remindMinutes, boolean privateToMe) {
            this(date, endDate, startTime, endTime, title, remindMinutes, privateToMe, null);
        }
        public ScheduleInput(LocalDate date, LocalTime startTime, LocalTime endTime, String title,
                Integer remindMinutes, boolean privateToMe) {
            this(date, null, startTime, endTime, title, remindMinutes, privateToMe);
        }
    }

    public static final int DEFAULT_MONTH_PAGE_SIZE = 200;
    public static final int MAX_MONTH_PAGE_SIZE = 500;

    @Transactional(readOnly = true)
    public MonthResponse month(Long userId, YearMonth yearMonth) {
        return month(userId, yearMonth, null, null);
    }

    // 큰 달력은 page·size로 일정을 나눠 읽는다. 둘 다 없으면 기존 화면처럼 그 달의 일정 전체를 돌려준다.
    @Transactional(readOnly = true)
    public MonthResponse month(Long userId, YearMonth yearMonth, Integer page, Integer size) {
        boolean paginated = page != null || size != null;
        int pageNumber = page == null ? 0 : page;
        int pageSize = size == null ? DEFAULT_MONTH_PAGE_SIZE : size;
        if (paginated && (pageNumber < 0 || pageSize < 1 || pageSize > MAX_MONTH_PAGE_SIZE)) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST,
                    "페이지는 0 이상, 페이지 크기는 1~" + MAX_MONTH_PAGE_SIZE + " 사이여야 합니다.");
        }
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
        List<Schedule> rows;
        boolean hasMore = false;
        if (!paginated) {
            rows = scheduleRepository.findForMonth(List.of(userId), start, end);
        } else {
            rows = scheduleRepository.findForMonthSlice(List.of(userId), start, end, pageSize + 1,
                    (long) pageNumber * pageSize);
            hasMore = rows.size() > pageSize;
            rows = rows.stream().limit(pageSize).toList();
        }
        List<ScheduleResponse> schedules = new ArrayList<>();
        Set<Long> recurringIds = rows.isEmpty() ? Set.of() : scheduleRepository.recurringIdsFor(rows);
        for (Schedule schedule : rows) {
            schedules.add(ScheduleResponse.from(schedule, recurringIds.contains(schedule.getId())));
        }
        for (DayLabel origin : scheduleRepository.originLabelsForMonth(rows, userId, start)) {
            dayLabels.add(DayLabelResponse.from(origin));
        }
        return new MonthResponse(yearMonth.toString(), labels, dayLabels, schedules, pageNumber,
                paginated ? pageSize : schedules.size(), hasMore);
    }

    // 0시 정각에 끝나는 일정(23:00 ~ 00:00)은 그날 밤에 끝나므로 다음 날로 넘어가지 않는다. 끝나는 시각이 없어도 넘어가지 않는다.
    public static boolean endsNextDay(Schedule schedule) {
        LocalTime endTime = schedule.getEndTime();
        return endTime != null && !endTime.equals(LocalTime.MIDNIGHT) && endTime.isBefore(schedule.getStartTime());
    }

    // 일정 하나에만 라벨을 붙인다. 화면이 말하지 않았으면(null) 그대로 두고, 번호 0은 라벨을 떼라는 뜻이다
    private void applyLabel(Long owner, Schedule schedule, Schedule.OccurrenceLabel wanted) {
        if (wanted != null) schedule.setOccurrenceLabel(resolveOccurrenceLabel(owner, wanted));
    }

    // 이 일정에 보이는 라벨(따로 정한 라벨, 없으면 시작 날짜의 라벨)의 지금 보상으로 스푼을 정해 적어 둔다.
    // 라벨이 그대로면 적어 둔 보상도 그대로 둔다. 라벨을 지워도 이미 정한 보상은 남는다
    public void fixReward(Long owner, Schedule schedule) {
        Long labelId = shownLabelId(owner, schedule);
        Long before = schedule.getSpoonLabelId();
        boolean deleted = labelId == null && before != null && before != DayLabel.CUSTOM_ID
                && labelRepository.findByIdAndUserId(before, owner).isEmpty();
        if (Objects.equals(before, labelId) || deleted) {
            return;
        }
        schedule.changeReward(labelId, labelId == null ? 0 : rewardOf(owner, labelId));
    }

    private Long shownLabelId(Long owner, Schedule schedule) {
        var own = schedule.getOccurrenceLabel();
        if (own != null && isUsable(owner, own.labelId())) {
            return own.labelId();
        }
        return dayLabelRepository.findByUserIdAndLabelDate(owner, schedule.getScheduleDate())
                .map(DayLabel::getLabelId).filter(id -> isUsable(owner, id)).orElse(null);
    }

    private boolean isUsable(Long owner, long labelId) {
        return labelId == DayLabel.CUSTOM_ID || labelRepository.findByIdAndUserId(labelId, owner).isPresent();
    }

    // '기타'는 직접 적은 이름이든, 이름이 '기타'인 내 라벨이든 사용자가 정한 '기타' 보상을 쓴다
    private int rewardOf(Long owner, long labelId) {
        Label label = labelId == DayLabel.CUSTOM_ID ? null
                : labelRepository.findByIdAndUserId(labelId, owner).orElseThrow();
        return label == null || SpoonPolicy.OTHER_LABEL.equals(label.getName())
                ? userRepository.findById(owner).orElseThrow().getOtherSpoonReward() : label.getSpoonReward();
    }

    // 일정을 완료하거나 완료를 취소한다. 처음 완료할 때만 스푼을 준다.
    // 취소해도 준 스푼은 그대로 두고, 다시 완료해도 또 주지 않는다 (기록의 이름이 일정 번호라서 한 번만 적힌다)
    @Transactional
    public CompletionResponse completeSchedule(Long userId, Long id, long revision, boolean completed) {
        lockUser(userId);
        Schedule schedule = lockMySchedule(userId, id, revision);
        int granted = 0;
        boolean alreadyRewarded = false;
        if (schedule.isCompleted() != completed) {
            schedule.changeCompleted(completed ? LocalDateTime.now(clock) : null);
            if (completed && schedule.getSpoonReward() > 0) {
                String sourceKey = "schedule:" + id;
                alreadyRewarded = spoonService.hasEntry(userId, sourceKey);
                if (!alreadyRewarded) {
                    granted = spoonService.earn(userId, schedule.getSpoonReward(), sourceKey).getAmount();
                }
            }
        }
        return new CompletionResponse(ScheduleResponse.from(schedule), granted, alreadyRewarded,
                spoonService.status(userId));
    }

    @Transactional(readOnly = true)
    public Schedule.OccurrenceLabel resolveOccurrenceLabel(Long owner, Schedule.OccurrenceLabel label) {
        if (label == null) return null;
        Long id = label.labelId();
        if (id == null || id < DayLabel.CUSTOM_ID) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "라벨을 다시 골라 주세요.");
        }
        if (id == 0L) return null;
        if (id == DayLabel.CUSTOM_ID) {
            String name = validatedCustomName(label.customName(), label.customColor());
            return new Schedule.OccurrenceLabel(id, name, label.customColor());
        }
        Label owned = labelRepository.findByIdAndUserId(id, owner)
                .orElseThrow(() -> new CalendarRuleException(HttpStatus.BAD_REQUEST, "라벨을 다시 골라 주세요."));
        return new Schedule.OccurrenceLabel(id, owned.getName(), owned.getColor());
    }

    @Transactional(readOnly = true)
    public Schedule.OccurrenceLabel occurrenceLabelForDate(Long owner, LocalDate date) {
        return dayLabelRepository.findByUserIdAndLabelDate(owner, date)
                .map(day -> resolveOccurrenceLabel(owner, new Schedule.OccurrenceLabel(
                        day.getLabelId(), day.getCustomName(), day.getCustomColor())))
                .orElse(null);
    }

    private static String validatedCustomName(String rawName, String color) {
        String name = rawName == null ? "" : Letters.clean(rawName);
        if (!Letters.hasVisible(name) || Letters.count(name) > Label.NAME_MAX) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST,
                    "기타 이름을 1~" + Label.NAME_MAX + "자로 입력해 주세요.");
        }
        if (color == null || !Label.COLORS.contains(color)) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "색을 다시 골라 주세요.");
        }
        return name;
    }

    @Transactional
    public DayLabel setDayLabel(Long userId, LocalDate date, DayLabelRequest request) {
        lockUser(userId);
        long labelId = request.labelId();
        boolean custom = labelId == DayLabel.CUSTOM_ID || request.customName() != null || request.customColor() != null;
        if (labelId != DayLabel.CUSTOM_ID) {
            Label label = labelRepository.findByIdAndUserId(labelId, userId).orElse(null);
            if (label == null || (custom && !"기타".equals(label.getName()))) {
                return null;
            }
        }
        String name = custom ? validatedCustomName(request.customName(), request.customColor()) : null;

        Optional<DayLabel> found = dayLabelRepository.findByUserIdAndLabelDate(userId, date);
        long now = found.map(DayLabel::getLabelId).orElse(0L);
        if (!custom && now == labelId) {
            return found.orElseThrow();
        }
        if (request.previousLabelId() != null && now != request.previousLabelId()) {
            throw dayLabelChanged();
        }
        DayLabel dayLabel = found.orElseGet(() -> new DayLabel(userId, date, labelId));
        checkCustomRevision(dayLabel, request.previousCustomRevision());
        if (custom) {
            dayLabel.changeCustomLabel(name, request.customColor());
        } else {
            dayLabel.changeLabel(labelId);
        }
        return found.isPresent() ? dayLabel : dayLabelRepository.save(dayLabel);
    }

    @Transactional
    public DayLabel setDayLabel(Long userId, LocalDate date, Long labelId, Long previousLabelId) {
        return setDayLabel(userId, date, new DayLabelRequest(labelId, previousLabelId, null, null, null));
    }

    @Transactional
    public DayLabel setDayLabel(Long userId, LocalDate date, Long labelId) {
        return setDayLabel(userId, date, labelId, null);
    }

    @Transactional
    public void clearDayLabel(Long userId, LocalDate date, long shownLabelId, String previousCustomRevision) {
        lockUser(userId);
        Optional<DayLabel> found = dayLabelRepository.findByUserIdAndLabelDate(userId, date);
        if (found.isEmpty()) {
            return;
        }
        if (found.get().getLabelId() != shownLabelId) {
            throw dayLabelChanged();
        }
        checkCustomRevision(found.get(), previousCustomRevision);
        dayLabelRepository.delete(found.get());
    }

    private static void checkCustomRevision(DayLabel current, String previousCustomRevision) {
        if (!Objects.equals(current.getCustomRevision(), previousCustomRevision)) {
            throw dayLabelChanged();
        }
    }

    private static CalendarRuleException dayLabelChanged() {
        return new CalendarRuleException(HttpStatus.CONFLICT,
                "다른 화면에서 이 날짜의 라벨이 바뀌었어요. 아무것도 바꾸지 않았으니, 새로 불러온 라벨을 확인한 뒤 다시 눌러 주세요.",
                CalendarRuleException.DAY_LABEL_CHANGED);
    }

    public record Created(Schedule schedule, boolean created) {
    }

    // 개수를 세기 전에 회원 줄을 잠근다. 같은 회원이 동시에 여러 개를 넣어도 차례로 세어서 제한을 같이 넘지 못한다.
    // requestId = 화면이 "일정 추가" 한 번마다 붙인 요청 번호 (없어도 된다). 이 회원이 같은 번호로 이미 만든 일정이 있으면
    // 새로 만들지 않고 그 일정을 돌려준다. 답을 못 받아 다시 눌러도 일정이 두 개 생기지 않는다 (독립 리뷰 C3).
    // 회원 줄을 잠근 뒤에 찾으므로, 같은 번호의 요청 두 개가 동시에 와도 뒤의 것은 앞의 것이 끝난 뒤에 찾아서 그 일정을 받는다
    @Transactional
    public Created createSchedule(Long userId, ScheduleInput input, String requestId) {
        return createSchedule(userId, input, requestId, false);
    }

    @Transactional
    public Created createSchedule(Long userId, ScheduleInput input, String requestId, boolean preventDuplicate) {
        return createSchedule(userId, input, requestId, preventDuplicate, true);
    }

    // 반복 일정의 추가 회차처럼 한 번의 작업 안에서 만들어지는 행은 활동을 따로 남기지 않는다.
    @Transactional
    public Created createOccurrence(Long userId, ScheduleInput input, String requestId) {
        return createSchedule(userId, input, requestId, false, false);
    }

    private Created createSchedule(Long userId, ScheduleInput input, String requestId, boolean preventDuplicate,
            boolean recordActivity) {
        checkPeriod(input, input.endDate());
        lockUser(userId);
        if (requestId != null) {
            Optional<Schedule> earlier = scheduleRepository.findByUserIdAndRequestId(userId, requestId);
            if (earlier.isPresent()) {
                return new Created(earlier.get(), false);
            }
        }
        if (preventDuplicate && alreadyScheduled(userId, input)) {
            throw new CalendarRuleException(HttpStatus.CONFLICT,
                    "같은 날짜와 시간에 같은 제목의 일정이 이미 있어요. 색상은 기존 일정의 편집에서 바꿔 주세요.",
                    "DUPLICATE_SCHEDULE");
        }
        LocalDateTime remindAt = Schedule.remindAtOf(input.date(), input.startTime(), input.remindMinutes());
        // 반복의 추가 회차는 과거일 수 있다. 막지 않고, 지난 알림만 보내지 않는다.
        if (recordActivity) {
            checkReminderNotPast(remindAt);
        }
        checkRoomOn(userId, input.date());
        if (scheduleRepository.countByUserId(userId) >= Schedule.MAX_PER_USER) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST,
                    "일정은 모두 " + Schedule.MAX_PER_USER + "개까지 넣을 수 있어요. 지난 일정을 지운 뒤 넣어 주세요.");
        }
        Schedule fresh = new Schedule(userId, input.date(), input.endDate(), input.startTime(),
                input.endTime(), input.title(), input.remindMinutes(), input.privateToMe(), requestId, input.allDay());
        fresh.applyDetails(input.details());
        applyLabel(userId, fresh, input.occurrenceLabel());
        fixReward(userId, fresh);
        LocalDateTime now = LocalDateTime.now(clock);
        if (!recordActivity && remindAt != null && remindAt.isBefore(now)) {
            fresh.skipReminder(now);
        }
        Schedule saved = scheduleRepository.save(fresh);
        if (recordActivity) {
            activity.record(userId, ActivityCategory.SCHEDULE, ActivityAction.CREATED, saved.getId(),
                    scheduleSummary("추가했어요", saved));
        }
        return new Created(saved, true);
    }

    public Schedule findByRequestId(Long userId, String requestId) {
        return scheduleRepository.findByUserIdAndRequestId(userId, requestId).orElse(null);
    }

    @Transactional
    public Schedule updateSchedule(Long userId, Long id, long revision, ScheduleInput input) {
        return update(userId, id, revision, input, false);
    }

    // 반복의 '전체'·'이번부터' 변경용. 이미 지난 회차는 지난 알림 때문에 전체를 막지 않는다.
    @Transactional
    public Schedule updateInSeries(Long userId, Long id, long revision, ScheduleInput input) {
        return update(userId, id, revision, input, true);
    }

    private Schedule update(Long userId, Long id, long revision, ScheduleInput input, boolean inSeries) {
        lockUser(userId);
        Schedule schedule = lockMySchedule(userId, id, revision);
        LocalDate endDate = input.endDate();
        if (endDate == null && schedule.getEndDate() != null) {
            // 종료 날짜를 모르는 구버전 화면: 시작일을 옮겨도 기존 일수를 유지한다.
            long span = ChronoUnit.DAYS.between(schedule.getScheduleDate(), schedule.getEndDate());
            endDate = input.date().plusDays(span);
        }
        checkPeriod(input, endDate);
        LocalDateTime now = LocalDateTime.now(clock);
        boolean skipReminder = false;
        if (schedule.wouldRearm(input.date(), input.startTime(), input.remindMinutes())) {
            LocalDateTime remindAt = Schedule.remindAtOf(input.date(), input.startTime(), input.remindMinutes());
            boolean alreadyPast = schedule.getStartAt().isBefore(now)
                    || schedule.getRemindAt() != null && schedule.getRemindAt().isBefore(now);
            if (inSeries && alreadyPast && remindAt.isBefore(now)) {
                skipReminder = true;
            } else {
                checkReminderNotPast(remindAt);
            }
        }
        if (!input.date().equals(schedule.getScheduleDate())) {
            checkRoomOn(userId, input.date());
        }
        boolean moved = schedule.isAllDay() != input.allDay()
                || !input.date().equals(schedule.getScheduleDate())
                || !input.startTime().equals(schedule.getStartTime())
                || !Objects.equals(input.endTime(), schedule.getEndTime())
                || !effectiveEnd(input.date(), endDate, input.startTime(), input.endTime()).equals(effectiveEnd(
                        schedule.getScheduleDate(), schedule.getEndDate(), schedule.getStartTime(), schedule.getEndTime()));
        schedule.applyDetails(input.details());
        applyLabel(userId, schedule, input.occurrenceLabel());
        schedule.update(input.date(), endDate, input.startTime(), input.endTime(), input.title(), input.remindMinutes(),
                input.privateToMe(), input.allDay());
        if (skipReminder) {
            schedule.skipReminder(now);
        }
        fixReward(userId, schedule);
        if (moved) events.publishEvent(new ScheduleTimeChanged(schedule.getId()));
        activity.record(userId, ActivityCategory.SCHEDULE, ActivityAction.UPDATED, schedule.getId(),
                scheduleSummary("수정했어요", schedule));
        return schedule;
    }

    private static void checkPeriod(ScheduleInput input, LocalDate endDate) {
        LocalTime end = input.endTime();
        if (endDate == null) {
            // 예전 방식: 시작보다 이른 시각은 다음 날, 같은 시각은 허용하지 않는다.
            if (input.startTime().equals(end)) {
                throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "끝나는 시각은 시작 시각과 달라야 합니다.");
            }
            endDate = effectiveEnd(input.date(), null, input.startTime(), end);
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

    @Transactional
    public void deleteSchedule(Long userId, Long id, long revision) {
        lockUser(userId);
        Schedule schedule = lockMySchedule(userId, id, revision);
        schedule.moveToTrash(LocalDateTime.now(clock));
        activity.record(userId, ActivityCategory.SCHEDULE, ActivityAction.DELETED, schedule.getId(),
                scheduleSummary("휴지통으로 옮겼어요", schedule));
    }

    private static String scheduleSummary(String verb, Schedule schedule) {
        return "일정 '" + schedule.getTitle() + "' " + verb;
    }

    private void checkReminderNotPast(LocalDateTime remindAt) {
        if (remindAt != null && remindAt.isBefore(LocalDateTime.now(clock))) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "알림 시각(" + remindAt.getMonthValue() + "월 "
                    + remindAt.getDayOfMonth() + "일 " + String.format("%02d:%02d", remindAt.getHour(), remindAt.getMinute())
                    + ")이 이미 지났어요. 알림을 더 짧게 고르거나 '알림 없음'으로 해 주세요.");
        }
    }

    private boolean alreadyScheduled(Long userId, ScheduleInput input) {
        LocalDate end = effectiveEnd(input.date(), input.endDate(), input.startTime(), input.endTime());
        return scheduleRepository.findByUserIdAndScheduleDateAndStartTime(userId, input.date(), input.startTime())
                .stream().anyMatch(row -> row.getTitle().equals(input.title())
                        && row.isAllDay() == input.allDay()
                        && Objects.equals(row.getEndTime(), input.endTime())
                        && end.equals(effectiveEnd(row.getScheduleDate(), row.getEndDate(), row.getStartTime(), row.getEndTime())));
    }

    private static LocalDate effectiveEnd(LocalDate date, LocalDate endDate, LocalTime start, LocalTime end) {
        if (endDate != null) return endDate;
        return end != null && end.isBefore(start) ? date.plusDays(1) : date;
    }

    private void checkRoomOn(Long userId, LocalDate date) {
        if (scheduleRepository.countByUserIdAndScheduleDate(userId, date) >= Schedule.MAX_PER_DAY) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST,
                    "하루에 일정은 " + Schedule.MAX_PER_DAY + "개까지 넣을 수 있어요.");
        }
    }

    // 변경·삭제·복원은 회원 → 일정 순으로 잠근다. 잠금 대기 중 다른 탭이 저장했을 수 있어 판 번호도 확인한다.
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

    private void lockUser(Long userId) {
        userRepository.findByIdForUpdate(userId).orElseThrow();
    }

}
