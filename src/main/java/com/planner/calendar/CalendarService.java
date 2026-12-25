package com.planner.calendar;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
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
import com.planner.common.RuleException;
import com.planner.label.Label;
import com.planner.label.LabelRepository;
import com.planner.label.LabelResponse;
import com.planner.spoon.SpoonPolicy;
import com.planner.spoon.SpoonService;
import com.planner.team.TeamShares;
import com.planner.user.UserRepository;

@Service
public class CalendarService {

    private final UserRepository userRepository;
    private final LabelRepository labelRepository;
    private final DayLabelRepository dayLabelRepository;
    private final ScheduleRepository scheduleRepository;
    private final SpoonService spoonService;
    private final ActivityService activity;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final TeamShares shares;

    public CalendarService(UserRepository userRepository, LabelRepository labelRepository,
            DayLabelRepository dayLabelRepository, ScheduleRepository scheduleRepository, SpoonService spoonService,
            ActivityService activity,
            Clock clock, ApplicationEventPublisher events, TeamShares shares) {
        this.shares = shares;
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
            Boolean allDay, Collection<Long> teamIds) {
        // teamIds가 null이면 보여 줄 팀을 고르지 않은 요청이다
        public ScheduleInput {
            if (allDay == null) {
                allDay = Schedule.resolveAllDay(null, startTime, endTime);
            }
            if (allDay) {
                startTime = LocalTime.MIDNIGHT;
                endTime = LocalTime.of(23, 59);
            }
        }

        public ScheduleInput(LocalDate date, LocalDate endDate, LocalTime startTime, LocalTime endTime, String title,
                Integer remindMinutes, boolean privateToMe, Schedule.Details details,
                Schedule.OccurrenceLabel occurrenceLabel, Boolean allDay) {
            this(date, endDate, startTime, endTime, title, remindMinutes, privateToMe, details, occurrenceLabel, allDay, null);
        }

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

    // 기존 화면은 page와 size를 모두 생략하고 한 달치 일정을 한 번에 받는다.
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

    // 자정에 끝나는 일정은 다음 날에 표시할 시간이 없다.
    public static boolean endsNextDay(Schedule schedule) {
        LocalTime endTime = schedule.getEndTime();
        return endTime != null && !endTime.equals(LocalTime.MIDNIGHT) && endTime.isBefore(schedule.getStartTime());
    }

    // 수정 시 occurrenceLabel을 생략하면 기존 라벨을 유지하고, labelId가 0이면 뗀다.
    private void applyLabel(Long owner, Schedule schedule, Schedule.OccurrenceLabel wanted) {
        if (wanted != null) schedule.setOccurrenceLabel(resolveOccurrenceLabel(owner, wanted));
    }

    // 보상은 적용한 라벨이 바뀔 때만 다시 정한다. 라벨 자체가 삭제돼 대체할 라벨이 없으면 기존 보상을 유지한다.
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
        // 설정에서 라벨을 지워도 일정에 남은 라벨의 확정 점수는 제목 수정 등으로 바뀌지 않는다.
        if (own != null && (own.labelId().equals(schedule.getSpoonLabelId()) || isUsable(owner, own.labelId()))) {
            return own.labelId();
        }
        return dayLabelRepository.findByUserIdAndLabelDate(owner, schedule.getScheduleDate())
                .map(DayLabel::getLabelId).filter(id -> isUsable(owner, id)).orElse(null);
    }

    private boolean isUsable(Long owner, long labelId) {
        return labelId == DayLabel.CUSTOM_ID || labelRepository.findByIdAndUserId(labelId, owner).isPresent();
    }

    // 직접 입력한 라벨과 이름이 ‘기타’인 라벨은 같은 보상 설정을 쓴다.
    private int rewardOf(Long owner, long labelId) {
        Label label = labelId == DayLabel.CUSTOM_ID ? null
                : labelRepository.findByIdAndUserId(labelId, owner).orElseThrow();
        return label == null || SpoonPolicy.OTHER_LABEL.equals(label.getName())
                ? userRepository.findById(owner).orElseThrow().getOtherSpoonReward() : label.getSpoonReward();
    }

    // 완료를 취소해도 지급 기록은 남겨 같은 일정에 두 번 지급하지 않는다.
    @Transactional
    public CompletionResponse completeSchedule(Long userId, Long id, long revision, boolean completed) {
        lockUser(userId);
        Schedule schedule = lockMySchedule(userId, id, revision);
        int granted = 0;
        boolean alreadyRewarded = false;
        if (schedule.isCompleted() != completed) {
            schedule.changeCompleted(completed ? LocalDateTime.now(clock) : null);
            // 끝낸 동안이나 예전 버전에서 날짜 라벨이 바뀌었으면 보상이 옛 라벨에 맞춰져 있다. 라벨을 직접 고른 일정은 이미 맞다.
            if (schedule.getOccurrenceLabel() == null) fixReward(userId, schedule);
            if (completed && schedule.getSpoonReward() > 0) {
                String sourceKey = "schedule:" + id;
                alreadyRewarded = spoonService.hasEntry(userId, sourceKey);
                if (!alreadyRewarded) {
                    granted = spoonService.recordActivity(userId, schedule.getSpoonReward(), sourceKey);
                }
            }
            if (completed && granted == 0) spoonService.checkIn(userId);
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
        if (dayLabel.getLabelId() != now) {
            scheduleRepository.changeDayReward(userId, date, dayLabel.getLabelId(), rewardOf(userId, dayLabel.getLabelId()));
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
        scheduleRepository.changeDayReward(userId, date, null, 0);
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

    @Transactional
    public Created createSchedule(Long userId, ScheduleInput input, String requestId) {
        return createSchedule(userId, input, requestId, false);
    }

    @Transactional
    public Created createSchedule(Long userId, ScheduleInput input, String requestId, boolean preventDuplicate) {
        return createSchedule(userId, input, requestId, preventDuplicate, true);
    }

    // 반복 일정은 추가 회차마다 활동 기록을 남기지 않는다.
    @Transactional
    public Created createOccurrence(Long userId, ScheduleInput input, String requestId) {
        return createSchedule(userId, input, requestId, false, false);
    }

    private Created createSchedule(Long userId, ScheduleInput input, String requestId, boolean preventDuplicate,
            boolean recordActivity) {
        checkPeriod(input, input.endDate());
        // 동시 요청이 같은 일정을 두 번 만들거나 한도를 넘기지 않도록 requestId 조회와 개수 확인 전에 회원 행을 잠근다.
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
        // 반복 회차는 과거에도 만들 수 있으므로 이미 지난 알림만 건너뛴다.
        if (recordActivity) {
            checkReminderNotPast(remindAt);
        }
        checkRoomOn(userId, input.date());
        if (scheduleRepository.countByUserId(userId) >= Schedule.MAX_PER_USER) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST,
                    "일정은 모두 " + Schedule.MAX_PER_USER + "개까지 넣을 수 있어요. 지난 일정을 지운 뒤 넣어 주세요.");
        }
        // 팀이 여럿인데 어느 팀인지 알 수 없으면 엉뚱한 팀에 보이지 않도록 나만 보기로 둔다
        TeamShares.Choice share = teamsFor(userId, input, List.of());
        if (share == null) {
            share = TeamShares.Choice.NONE;
        }
        Schedule fresh = new Schedule(userId, input.date(), input.endDate(), input.startTime(),
                input.endTime(), input.title(), input.remindMinutes(), !share.shared(), requestId, input.allDay());
        fresh.shareWith(share.teamIds());
        fresh.applyDetails(input.details());
        applyLabel(userId, fresh, input.occurrenceLabel());
        fixReward(userId, fresh);
        LocalDateTime now = LocalDateTime.now(clock);
        if (!recordActivity && remindAt != null && remindAt.isBefore(now)) {
            fresh.skipReminder(now);
        }
        Schedule saved = scheduleRepository.save(fresh);
        if (recordActivity) {
            spoonService.recordFirst(userId, SpoonService.First.EVENT);
            activity.record(userId, ActivityCategory.SCHEDULE, ActivityAction.CREATED, saved.getId(),
                    scheduleSummary("추가했어요", saved));
        }
        return new Created(saved, true);
    }

    private TeamShares.Choice teamsFor(Long userId, ScheduleInput input, List<Long> current) {
        try {
            return shares.choose(userId, !input.privateToMe(), input.teamIds(), current);
        } catch (RuleException e) {
            throw new CalendarRuleException(e.getStatus(), e.getMessage());
        }
    }

    public Schedule findByRequestId(Long userId, String requestId) {
        return scheduleRepository.findByUserIdAndRequestId(userId, requestId).orElse(null);
    }

    @Transactional
    public Schedule updateSchedule(Long userId, Long id, long revision, ScheduleInput input) {
        return update(userId, id, revision, input, false);
    }

    // 지난 회차의 알림 때문에 ‘전체’나 ‘이번부터’ 수정이 막히지 않게 한다.
    @Transactional
    public Schedule updateInSeries(Long userId, Long id, long revision, ScheduleInput input) {
        return update(userId, id, revision, input, true);
    }

    private Schedule update(Long userId, Long id, long revision, ScheduleInput input, boolean inSeries) {
        lockUser(userId);
        Schedule schedule = lockMySchedule(userId, id, revision);
        LocalDate endDate = input.endDate();
        if (endDate == null && schedule.getEndDate() != null) {
            // 종료일을 보내지 않는 구버전 화면에서도 기존 기간을 유지한다.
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
            // 아직 시작하지 않은 회차에 알림만 새로 넣은 것이면 지난 알림을 건너뛴다. 지난 날로 옮기는 수정은 전처럼 막는다.
            boolean stillAhead = input.allDay() ? !input.date().isBefore(now.toLocalDate())
                    : !input.date().atTime(input.startTime()).isBefore(now);
            if (inSeries && (alreadyPast || stillAhead) && remindAt.isBefore(now)) {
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
        TeamShares.Choice share = teamsFor(userId, input, schedule.getTeamIds());
        if (share == null) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.");
        }
        schedule.applyDetails(input.details());
        applyLabel(userId, schedule, input.occurrenceLabel());
        schedule.shareWith(share.teamIds());
        schedule.update(input.date(), endDate, input.startTime(), input.endTime(), input.title(), input.remindMinutes(),
                !share.shared(), input.allDay());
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
            // 종료일이 없는 구버전 요청에서는 시작보다 이른 종료 시각을 다음 날로 본다.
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
                        && end.equals(effectiveEnd(row.getScheduleDate(), row.getEndDate(), row.getStartTime(), row.getEndTime()))
                        && !shownToOtherTeams(row, input));
    }

    // 서로 다른 팀에만 보여 주는 같은 일정은 중복이 아니다.
    // 팀을 적지 않은 요청은 하나뿐인 팀에 보이거나 나만 보기로 저장되므로 지금처럼 중복으로 본다.
    private static boolean shownToOtherTeams(Schedule row, ScheduleInput input) {
        return !input.privateToMe() && input.teamIds() != null && !input.teamIds().isEmpty()
                && !row.isPrivateToMe() && !row.getTeamIds().isEmpty()
                && Collections.disjoint(row.getTeamIds(), input.teamIds());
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

    // 변경·삭제·복원은 회원 행부터 잠근다. 대기 중 다른 탭이 저장했을 수 있어 일정 행을 잠근 뒤 revision을 확인한다.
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
