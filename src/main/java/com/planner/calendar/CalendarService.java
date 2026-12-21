// ====================================================================================
// 이 파일 한눈에 보기: CalendarService.java
// ====================================================================================
// [한마디로]
// 내 캘린더에서 실제로 일어나는 일을 처리하는 곳이에요. 한 달 치 읽기, 날짜에 라벨 붙이기·떼기,
// 일정 만들기·고치기·지우기가 여기에 있어요. 서비스(Service)는 식당의 주방 같은 거예요.
// 주문 받는 직원(CalendarController)이 넘겨준 주문서를 보고, 규칙대로 장부(DB)를 읽고 적어요.
//
// [왜 필요한가요]
// 규칙(하루 50개 제한, 지난 시각 알림 거절, 일정 기간 검사, 다른 화면과 부딪힘 막기)을 한 곳에
// 모아 두려고요. 이 파일이 없으면 규칙이 여기저기 흩어지고, 같은 규칙을 다르게 지키는 실수가 생겨요.
//
// [사이트에서 언제 실행되나요]
// 달력 화면이 요청을 보내면 CalendarController 가 받아서 이 파일의 메서드를 불러요.
// 어떤 버튼이 어떤 메서드를 부르는지는 CalendarController 에서 확인할 수 있어요.
// 일정 파일 가져오기(IcalExchange)와 반복 일정 만들기(RepeatService)도 일정을 만들 때
// 이 파일의 createSchedule 을 불러요.
//
// [앞뒤로 이어지는 파일]
// CalendarController, IcalExchange, RepeatService → 이 파일 → UserRepository, LabelRepository,
// DayLabelRepository, ScheduleRepository (모두 DB 창고 담당). 틀렸을 때는 CalendarRuleException 으로
// 알려요. 라벨 지우기를 맡은 LabelService 도 이 파일과 같은 회원 줄을 잠가요.
//
// [이 파일에 나오는 낯선 말]
// - 서비스(@Service): 실제 규칙을 처리하는 곳이라는 이름표예요.
// - 리포지토리(Repository): DB 에서 꺼내고 넣는 일을 맡는 창고 담당이에요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부 없던 일이 돼요.
// - 줄 잠그기: 어떤 줄을 고치는 동안 다른 요청이 같은 줄을 건드리지 못하게 기다리게 하는 거예요.
// - 판 번호(revision): 일정이 고쳐질 때마다 1씩 올라가는 번호예요. 낡은 화면을 알아보는 데 써요.
// - 409: 이미 있는 것과 부딪혔다는 뜻의 응답 번호예요. 400 은 보낸 내용이 잘못됐다는 뜻이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar 폴더(패키지)에 있어요. 달력과 일정에 관한 코드를 모아 둔 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock: 지금이 몇 시인지 알려 주는 시계. ChronoUnit: 날짜 사이의 일수를 세는 도구 (자바 기본 도구)
// - LocalDate / LocalTime / LocalDateTime / YearMonth: 날짜 / 시각 / 날짜와 시각 / 연도와 달을 담는 상자
// - HttpStatus: 200, 400 같은 응답 번호에 이름을 붙여 둔 목록 (스프링)
// - CalendarResponses.***: 화면에 돌려줄 답의 양식들 (같은 폴더의 CalendarResponses 안에 있어요)
// - Label, LabelRepository, LabelResponse: 라벨 카드, 라벨 창고 담당, 라벨 답 양식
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

// 내 캘린더의 실제 일: 한 달 읽기, 날짜 라벨 붙이기·떼기, 일정 만들기·고치기·지우기.
// CalendarController 는 입력 검사와 답만 하고, DB 를 바꾸는 일은 여기서 한 트랜잭션(@Transactional) 안에서 한다.
//
// 같은 줄을 거의 동시에 바꾸는 요청이 와도 하나씩 차례로 처리되게 먼저 잠근다
// (예: 같은 사람이 두 탭에서 동시에 저장 버튼을 눌러도, 식당 주방에서 한 장부를 한 사람씩 쓰듯 차례로 처리해요)
// - 날짜 라벨 붙이기·떼기: 회원 줄을 잠근다. 라벨 지우기(LabelService.delete)도 같은 회원 줄을 잠그므로,
//   "라벨이 내 것인지 확인한 뒤 저장하기 전에 그 라벨이 지워져서, 지워진 라벨을 가리키는 날짜가 남는" 일이 없다
// - 일정 고치기·지우기: 그 일정 줄을 잠근다. 알림 작업이 같은 줄에 "처리했다"는 표시를 남기는 일과 차례로 처리되어,
//   고치기가 그 표시를 옛 값으로 덮어써서 같은 알림이 두 번 가는 일이 없다.
//   잠근 뒤에는 화면이 받은 판 번호(revision)와 지금 판 번호를 비교해서, 낡은 화면의 저장을 막는다 (독립 리뷰 B2·C1·D1·E1)
// - 일정 넣기와 고치기는 그 전에 회원 줄을 먼저 잠근다 (하루 50개 제한을 같은 회원의 동시 요청이 같이 넘지 못하게).
//   잠그는 순서는 언제나 회원 줄 → 일정 줄이다. 거꾸로 잠그는 곳이 없어서 서로 기다리다 멈추지 않는다
//
// @Service: "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요. 스프링이 켜질 때 이 클래스의 객체를
// 하나 만들어 보관해 두고, 컨트롤러가 필요하다고 하면 그것을 넣어 줘요.
@Service
public class CalendarService {

    // 아래 네 개는 DB 창고 담당이에요. (문법) private final 은 "이 클래스 안에서만 쓰고, 한 번 정하면 바꾸지 않는다"예요.
    // 회원 장부 담당. 회원 줄을 잠글 때 써요.
    private final UserRepository userRepository;
    // 라벨 장부 담당. 날짜에 붙이려는 라벨이 내 것인지 확인할 때 써요.
    private final LabelRepository labelRepository;
    // "어느 날짜에 어느 라벨" 장부 담당
    private final DayLabelRepository dayLabelRepository;
    // 일정 장부 담당
    private final ScheduleRepository scheduleRepository;
    private final SpoonService spoonService;
    private final ActivityService activity;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public CalendarService(UserRepository userRepository, LabelRepository labelRepository,
            DayLabelRepository dayLabelRepository, ScheduleRepository scheduleRepository, SpoonService spoonService,
            ActivityService activity,
            Clock clock, ApplicationEventPublisher events) {
        this.events = events;
        // (문법) this.x = x 는 "받은 값 x 를 이 객체의 칸 x 에 넣는다"예요.
        this.userRepository = userRepository;
        this.labelRepository = labelRepository;
        this.dayLabelRepository = dayLabelRepository;
        this.scheduleRepository = scheduleRepository;
        this.spoonService = spoonService;
        this.activity = activity;
        this.clock = clock;
    }

    // 일정을 만들거나 고칠 때 쓰는 값 (컨트롤러가 검사하고 글자를 날짜·시각으로 바꾼 뒤)
    // (문법) record 는 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
    // 칸: 시작 날짜, 종료 날짜(없을 수 있음 = 하루짜리나 예전 방식), 시작 시각, 끝 시각(없을 수 있음), 제목,
    // 알림(몇 분 전, 없을 수 있음), 나만 보기 여부, 부가 내용 Schedule.Details(메모·주소·회의 주소·색, 없을 수 있음)
    public record ScheduleInput(LocalDate date, LocalDate endDate, LocalTime startTime, LocalTime endTime, String title,
            Integer remindMinutes, boolean privateToMe, Schedule.Details details, Schedule.OccurrenceLabel occurrenceLabel,
            Boolean allDay) {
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
                Integer remindMinutes, boolean privateToMe, Schedule.Details details) {
            this(date, endDate, startTime, endTime, title, remindMinutes, privateToMe, details, null, null);
        }

        // 아래 두 개는 칸이 적은 모양으로도 만들 수 있게 해 주는 생성자예요. 빠진 칸은 null(비어 있음)로 채워서
        // 맨 위의 전체 칸 생성자를 불러요. 첫째는 부가 내용이 없는 모양이에요.
        public ScheduleInput(LocalDate date, LocalDate endDate, LocalTime startTime, LocalTime endTime, String title,
                Integer remindMinutes, boolean privateToMe) {
            this(date, endDate, startTime, endTime, title, remindMinutes, privateToMe, null);
        }
        // 둘째는 종료 날짜까지 없는 예전 모양이에요.
        public ScheduleInput(LocalDate date, LocalTime startTime, LocalTime endTime, String title,
                Integer remindMinutes, boolean privateToMe) {
            this(date, null, startTime, endTime, title, remindMinutes, privateToMe);
        }
    }

    public static final int DEFAULT_MONTH_PAGE_SIZE = 200;
    public static final int MAX_MONTH_PAGE_SIZE = 500;

    // ------------------------------------------------------------------------------
    // month: 한 달 치 내 캘린더 읽기
    // ------------------------------------------------------------------------------
    // [하는 일] 그 달의 내 라벨 목록, 날짜 라벨, 일정을 한 묶음으로 모아 돌려줘요.
    // [언제 불리나요] 달력 화면이 어느 한 달을 보여 달라고 요청할 때 CalendarController 가 불러요.
    // [받는 것] userId = 로그인한 회원 번호, yearMonth = 어느 달인지 (예: 2026-12)
    // [돌려주는 것] 달, 라벨들, 날짜 라벨들, 일정들을 담은 MonthResponse(답 양식)
    //
    // 한 달 치 내 캘린더: 내 라벨 목록, 그 달의 날짜 라벨, 그 달의 일정.
    // 일정은 시작한 달에 관계없이 이달과 겹치면 원본 한 건을 보낸다.
    //
    // @Transactional(readOnly = true): 읽기만 하는 묶음이라는 표시예요. 이 안에서는 DB 를 고치지 않아요.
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
        // 그 달의 첫날(예: 12월 1일)과 마지막 날(12월 31일)이에요. 읽을 범위를 정하는 데 써요.
        LocalDate start = yearMonth.atDay(1);
        LocalDate end = yearMonth.atEndOfMonth();

        // 1단계. 내 라벨을 정렬 순서대로 꺼내서 화면에 돌려줄 양식(LabelResponse)으로 바꿔 담아요.
        // (문법) for (A a : 목록) 은 목록의 것을 하나씩 꺼내 a 에 넣으며 반복해요.
        List<LabelResponse> labels = new ArrayList<>();
        for (Label label : labelRepository.findByUserIdOrderBySortOrderAsc(userId)) {
            labels.add(LabelResponse.from(label));
        }
        // 2단계. 이 달 안에 있는 날짜 라벨(어느 날에 어느 라벨이 붙었는지)을 같은 방식으로 담아요.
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
        // 4단계. 지난달에 시작한 여러 날 일정은 시작한 날이 이달 밖이라 위 2단계에 그 날짜의 라벨이 없어요.
        // 그 시작 날짜의 라벨(originLabelsForMonth)을 더해서, 이달 화면에서도 일정에 라벨 색이 이어지게 해요.
        for (DayLabel origin : scheduleRepository.originLabelsForMonth(rows, userId, start)) {
            dayLabels.add(DayLabelResponse.from(origin));
        }
        return new MonthResponse(yearMonth.toString(), labels, dayLabels, schedules, pageNumber,
                paginated ? pageSize : schedules.size(), hasMore);
    }

    // 자정에 끝나는 일정은 다음 날에 표시할 시간이 없다.
    // ------------------------------------------------------------------------------
    // endsNextDay: 다음 날 새벽까지 이어지는 일정인가
    // ------------------------------------------------------------------------------
    // [하는 일] 일정이 밤을 넘겨 다음 날까지 이어지는지 알려 줘요. 맞으면 true, 아니면 false 예요.
    // [언제 불리나요] 이 파일에서는 부르지 않아요. 팀 캘린더 쪽에서도 같은 규칙을 쓸 수 있게 열어 둔 메서드예요.
    // [예] 22:00 ~ 07:00 은 true, 23:00 ~ 00:00 은 false, 끝나는 시각이 없으면 false
    //
    // 다음 날 새벽까지 이어지는 일정인지: 끝나는 시각이 시작보다 이르다 (나이트 근무 22:00 ~ 07:00).
    // 0시 정각에 끝나는 일정(23:00 ~ 00:00)은 그날 밤에 끝나므로 다음 날로 넘어가지 않는다. 끝나는 시각이 없어도 넘어가지 않는다.
    // 화면의 dates.ts endsNextDay 와 같은 규칙이다 (둘이 같아야 한다). 팀 캘린더도 같은 규칙을 쓸 수 있게 열어 둔다
    // (문법) public static 이라서 객체 없이 CalendarService.endsNextDay(...) 로 어디서나 부를 수 있어요.
    public static boolean endsNextDay(Schedule schedule) {
        LocalTime endTime = schedule.getEndTime();
        // 세 조건이 모두 맞아야 true 예요. (문법) && 는 "그리고", != null 은 "비어 있지 않다"예요.
        // 1) 끝나는 시각이 있다  2) 그 시각이 0시 정각이 아니다  3) 끝나는 시각이 시작 시각보다 이르다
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
        if (own != null && isUsable(owner, own.labelId())) {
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

    // ------------------------------------------------------------------------------
    // setDayLabel: 날짜에 라벨 붙이기
    // ------------------------------------------------------------------------------
    // [하는 일] 어느 날짜에 라벨을 붙여요. 그 날짜에 이미 라벨이 있으면 새 라벨로 바꿔요.
    // [언제 불리나요] 날짜에 라벨을 붙이는 요청이 오면 CalendarController 가 불러요.
    // 실제 기타 번호로 요청해도 날짜별 이름·색을 지정하면 -1로 저장해요.
    // 기존 기타 번호만 보내는 예전 화면은 일반 라벨로 계속 쓸 수 있어요.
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
        // 일반 라벨만 같은 번호면 그대로 성공해요. 기타는 같은 -1이어도 내용이 바뀔 수 있어요.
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

    // 화면이 본 라벨을 비교하지 않고 붙인다 (서버 안의 자동 테스트만 쓴다).
    // 같은 클래스 안에서 부르면 위 메서드의 @Transactional 이 걸리지 않으므로 여기에도 붙인다
    // (같은 이름의 메서드를 받는 값만 다르게 두 개 만드는 것을 오버로딩이라고 해요. 이것은 비교 없이 위 것을 불러요)
    @Transactional
    public DayLabel setDayLabel(Long userId, LocalDate date, Long labelId) {
        return setDayLabel(userId, date, labelId, null);
    }

    // ------------------------------------------------------------------------------
    // clearDayLabel: 날짜의 라벨 떼기
    // ------------------------------------------------------------------------------
    // [하는 일] 날짜에 붙은 라벨을 뗘요(그 줄을 지워요).
    // [언제 불리나요] 날짜의 라벨을 떼는 요청이 오면 CalendarController 가 불러요.
    // [받는 것] userId = 회원 번호, date = 날짜, shownLabelId = 화면이 그 날짜에 보던 라벨 번호
    // [돌려주는 것] 없어요(void). 다른 화면에서 바꿨으면 409 예외를 던져요.
    //
    // 날짜의 라벨을 뗀다. shownLabelId = 화면이 그 날짜에 보던 라벨 번호.
    // 이미 없으면 아무것도 하지 않는다. 지금 붙은 라벨이 화면이 본 것과 다르면(다른 화면에서 바꿈) 그 라벨을 떼지 않고 409
    @Transactional
    public void clearDayLabel(Long userId, LocalDate date, long shownLabelId, String previousCustomRevision) {
        // 위 setDayLabel 과 같이 회원 줄을 먼저 잠그고, 그 날짜의 줄을 찾아요.
        lockUser(userId);
        Optional<DayLabel> found = dayLabelRepository.findByUserIdAndLabelDate(userId, date);
        // 이미 없으면 뗄 것이 없으니 조용히 끝내요. (문법) return; 은 값 없이 메서드를 끝내는 거예요.
        if (found.isEmpty()) {
            return;
        }
        // 화면이 본 라벨과 지금 붙은 라벨이 다르면 다른 화면에서 바꾼 거예요. 떼지 않고 409 로 알려요.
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

    // "다른 화면에서 이 날짜의 라벨이 바뀌었다"는 409 예외를 만들어 돌려주는 도우미예요.
    // 붙이기와 떼기 두 곳에서 같은 문장을 쓰려고 한 곳에 모아 뒀어요. 예외를 던지는 일(throw)은 부른 쪽이 해요.
    // 마지막 칸(DAY_LABEL_CHANGED)은 화면이 어떤 종류의 부딪힘인지 알아보는 이름표예요.
    private static CalendarRuleException dayLabelChanged() {
        return new CalendarRuleException(HttpStatus.CONFLICT,
                "다른 화면에서 이 날짜의 라벨이 바뀌었어요. 아무것도 바꾸지 않았으니, 새로 불러온 라벨을 확인한 뒤 다시 눌러 주세요.",
                CalendarRuleException.DAY_LABEL_CHANGED);
    }

    // 일정 만들기의 결과. created = 이번에 새로 만들었는지 (false = 같은 요청 번호로 먼저 만든 일정을 돌려줌)
    public record Created(Schedule schedule, boolean created) {
    }

    // ------------------------------------------------------------------------------
    // createSchedule: 일정 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 새 일정을 저장해요. 기간, 제한(하루 50개, 모두 5000개), 알림 시각을 먼저 확인해요.
    // [언제 불리나요] 일정을 새로 추가하는 요청이 오면 CalendarController 가 불러요.
    //   일정 파일 가져오기(IcalExchange)와 반복 일정 만들기(RepeatService)도 같은 메서드로 일정을 만들어요.
    // [받는 것] userId = 회원 번호, input = 일정 내용, requestId = 화면이 붙인 요청 번호 (없을 수 있음)
    // [돌려주는 것] Created (만든 일정과, 이번에 새로 만들었는지 여부)
    //
    // 일정을 만든다. 알림을 골랐는데 알릴 시각이 이미 지났으면 400 (아래 checkReminderNotPast).
    // 하루에 50개, 모두 합쳐 5000개를 넘으면 400 (독립 리뷰 F6: 끝없이 넣어 1GB 서버의 DB 를 채우는 일을 막는다).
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

    // 반복 일정은 추가 회차마다 활동 기록을 남기지 않는다.
    @Transactional
    public Created createOccurrence(Long userId, ScheduleInput input, String requestId) {
        return createSchedule(userId, input, requestId, false, false);
    }

    private Created createSchedule(Long userId, ScheduleInput input, String requestId, boolean preventDuplicate,
            boolean recordActivity) {
        // 0단계. 일정 기간(시작·종료 날짜와 시각)이 말이 되는지 먼저 봐요. 회원 줄을 잠그기 전이라 가볍게 거절할 수 있어요.
        checkPeriod(input, input.endDate());
        // 동시 요청이 같은 일정을 두 번 만들거나 한도를 넘기지 않도록 requestId 조회와 개수 확인 전에 회원 행을 잠근다.
        // 1단계. 회원 줄을 잠가요. 이 뒤에 개수를 세므로, 동시에 온 요청도 한 줄로 서서 차례로 세어요.
        lockUser(userId);
        // 2단계. 같은 요청 번호로 이미 만든 일정이 있으면 새로 만들지 않고 그것을 돌려줘요(created = false).
        // (그 번호로 만든 일정이 지금 휴지통에 있으면, ScheduleRepository 의 findByUserIdAndRequestId 가 409 로 알려요)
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
        // 4단계. 통과했으니 일정 카드를 만들어요. 종료 날짜(endDate)가 있으면 여러 날 일정이 돼요.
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

    // 같은 요청 번호로 먼저 만든 일정 (DB 의 "한 번호 한 줄" 약속에 걸린 뒤 다시 찾을 때). 없으면 null
    public Schedule findByRequestId(Long userId, String requestId) {
        return scheduleRepository.findByUserIdAndRequestId(userId, requestId).orElse(null);
    }

    // ------------------------------------------------------------------------------
    // updateSchedule: 일정 고치기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 일정의 내용을 바꿔요. 화면이 낡은 내용을 보고 있었다면 거절해요.
    // [언제 불리나요] 일정을 고치는 요청이 오면 CalendarController 가 불러요.
    // [받는 것] userId = 회원 번호, id = 일정 번호, revision = 화면이 받은 판 번호, input = 새 내용
    // [돌려주는 것] 고쳐진 Schedule. 일정이 없으면 404, 판 번호가 다르면 409 예외를 던져요.
    //
    // 내 일정을 고친다. revision = 화면이 이 일정을 받았을 때의 판 번호.
    // 1. 일정 줄을 잠그고 읽는다. 내 일정이 아니면(남의 것이거나 이미 지워짐) 404
    // 2. 지금 판 번호가 화면이 받은 판 번호와 다르면 409. 다른 탭·다른 기기에서 그사이 고친 것이다.
    //    낡은 화면의 값(예: "나만 보기" 꺼짐)으로 덮어쓰면 그쪽에서 고친 것이 모르는 사이에 사라지므로 아무것도 바꾸지 않는다
    // 3. 같으면 고치고 판 번호를 1 올린다. 잠근 채로 비교하므로, 같은 판 번호로 두 화면이 동시에 저장해도 하나만 된다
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
        // 회원 줄 → 일정 줄 순서로 잠근다 (일정 넣기와 같은 순서. 다른 날짜로 옮길 때 그날의 개수를 차례로 세려고)
        lockUser(userId);
        // 일정 줄을 잠그고 읽어요. 없거나 판 번호가 다르면 이 줄에서 예외가 나서 아래는 실행되지 않아요.
        Schedule schedule = lockMySchedule(userId, id, revision);
        LocalDate endDate = input.endDate();
        if (endDate == null && schedule.getEndDate() != null) {
            // 종료일을 보내지 않는 구버전 화면에서도 기존 기간을 유지한다.
            // 종료 날짜를 모르는 구버전 화면: 시작일을 옮겨도 기존 일수를 유지한다.
            // 예: 12일~14일(이틀 차이) 일정을 구버전 화면에서 20일로 옮기면 20일~22일이 돼요.
            long span = ChronoUnit.DAYS.between(schedule.getScheduleDate(), schedule.getEndDate());
            endDate = input.date().plusDays(span);
        }
        // 기간 검사는 이렇게 정해진 종료 날짜로 해요.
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
        // 다른 날짜로 옮기면 그날에 자리가 있는지 본다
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
        // 바뀐 값은 이 메서드가 끝날 때(트랜잭션이 끝날 때) DB 에 저장된다
        return schedule;
    }

    // 일정 기간이 말이 되는지 검사해요. 틀리면 400 예외를 던지고, 괜찮으면 아무 일도 없이 지나가요.
    // endDate = 종료 날짜. 비어 있으면(null) 종료 날짜 없는 예전 방식이에요.
    private static void checkPeriod(ScheduleInput input, LocalDate endDate) {
        LocalTime end = input.endTime();
        if (endDate == null) {
            // 종료일이 없는 구버전 요청에서는 시작보다 이른 종료 시각을 다음 날로 본다.
            // 예전 방식: 시작보다 이른 시각은 다음 날, 같은 시각은 허용하지 않는다.
            // (예: 22:00 ~ 07:00 은 다음 날 아침까지라서 괜찮고, 09:00 ~ 09:00 은 400 이에요)
            if (input.startTime().equals(end)) {
                throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "끝나는 시각은 시작 시각과 달라야 합니다.");
            }
            endDate = effectiveEnd(input.date(), null, input.startTime(), end);
        }
        if (!DateTexts.isUsableYear(endDate.getYear())) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "종료 날짜가 올바르지 않습니다.");
        }
        // days = 시작 날짜와 종료 날짜 사이의 일수예요. 같은 날이면 0, 하루 뒤면 1이에요.
        long days = ChronoUnit.DAYS.between(input.date(), endDate);
        if (days < 0) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "종료 날짜는 시작 날짜보다 빠를 수 없습니다.");
        }
        // 시작일과 종료일을 둘 다 세는 최대 일수(Schedule 의 MAX_RANGE_DAYS)를 넘으면 안 돼요.
        if (days >= Schedule.MAX_RANGE_DAYS) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST,
                    "일정 기간은 시작일과 종료일을 포함해 최대 " + Schedule.MAX_RANGE_DAYS + "일입니다.");
        }
        // 같은 날 안에서 끝나는 일정은 끝나는 시각이 시작 시각보다 늦어야 해요.
        if (days == 0 && end != null && !end.isAfter(input.startTime())) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "같은 날에는 끝나는 시각이 시작 시각보다 늦어야 합니다.");
        }
        // 여러 날 일정은 끝나는 시각이 꼭 있어야 해요.
        if (days > 0 && end == null) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "여러 날 일정은 끝나는 시각을 입력해 주세요.");
        }
    }

    // ------------------------------------------------------------------------------
    // deleteSchedule: 일정 지우기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 일정 하나를 지워요. 완전히 없애지 않고 휴지통으로 옮겨요(Schedule 의 moveToTrash).
    // [언제 불리나요] 일정을 지우는 요청이 오면 CalendarController 가 불러요.
    // [받는 것] 회원 번호, 일정 번호, 화면이 받은 판 번호  [돌려주는 것] 없어요(void)
    //
    // 내 일정을 지운다. 고치기와 같은 순서로 확인한다 (없으면 404, 판 번호가 다르면 409)
    @Transactional
    public void deleteSchedule(Long userId, Long id, long revision) {
        // 회원 줄을 먼저 잠그고, 일정 줄을 잠그고 확인(lockMySchedule)한 뒤, 통과한 그 일정을 휴지통으로 옮겨요.
        // 지운 시각은 시계(clock)가 알려 주는 지금 시각으로 적어요. 이 일정은 이제 달력에 나오지 않아요.
        lockUser(userId);
        Schedule schedule = lockMySchedule(userId, id, revision);
        schedule.moveToTrash(LocalDateTime.now(clock));
        activity.record(userId, ActivityCategory.SCHEDULE, ActivityAction.DELETED, schedule.getId(),
                scheduleSummary("휴지통으로 옮겼어요", schedule));
    }

    private static String scheduleSummary(String verb, Schedule schedule) {
        return "일정 '" + schedule.getTitle() + "' " + verb;
    }

    // 알릴 시각이 이미 지났으면 400. 예전에는 받아 두고 1분 알림 작업이 처리하게 했는데, 지난 시각의 알림이
    // 쌓이면(누가 일부러 많이 넣으면) 작업이 그것부터 처리하느라 다른 사람의 알림이 늦거나 빠졌다 (독립 리뷰 E3)
    private void checkReminderNotPast(LocalDateTime remindAt) {
        // remindAt 이 null 이면 알림을 고르지 않은 것이라 검사할 것이 없어요.
        // 있으면 지금 시각(시계 clock 이 알려 주는 한국 시간)보다 앞인지 봐요.
        if (remindAt != null && remindAt.isBefore(LocalDateTime.now(clock))) {
            // 지났으면 "몇 월 며칠 몇 시 몇 분이 이미 지났다"는 문장을 만들어 400 으로 알려요.
            // (문법) String.format("%02d:%02d", 9, 5) 는 숫자를 두 자리로 맞춰 "09:05" 로 만들어요.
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

    // 그날 일정이 이미 50개면 400
    private void checkRoomOn(Long userId, LocalDate date) {
        // 그 회원의 그 날짜 일정 수를 세서, 하루 제한(Schedule 의 MAX_PER_DAY)에 이르렀는지 봐요.
        if (scheduleRepository.countByUserIdAndScheduleDate(userId, date) >= Schedule.MAX_PER_DAY) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST,
                    "하루에 일정은 " + Schedule.MAX_PER_DAY + "개까지 넣을 수 있어요.");
        }
    }

    // 변경·삭제·복원은 회원 행부터 잠근다. 대기 중 다른 탭이 저장했을 수 있어 일정 행을 잠근 뒤 revision을 확인한다.
    // 내 일정 줄을 잠그고 읽은 뒤 판 번호를 비교한다
    private Schedule lockMySchedule(Long userId, Long id, long revision) {
        // 일정 번호와 회원 번호가 모두 맞는 줄을 잠그고 읽어요. 남의 일정이거나 없으면 404(그런 것이 없어요)예요.
        // (문법) orElseThrow(() -> ...) 는 "상자가 비었으면 이 예외를 던져라"예요. () -> 는 이름 없는 짧은 메서드(람다)예요.
        Schedule schedule = scheduleRepository.findByIdAndUserIdForUpdate(id, userId)
                .orElseThrow(() -> new CalendarRuleException(HttpStatus.NOT_FOUND, "일정을 찾을 수 없습니다."));
        // 지금 판 번호가 화면이 받은 판 번호와 다르면 낡은 화면이 보낸 요청이에요. 409 로 거절해요.
        if (schedule.getRevision() != revision) {
            throw new CalendarRuleException(HttpStatus.CONFLICT,
                    "다른 화면에서 이 일정이 바뀌었어요. 아무것도 바꾸지 않았으니, 새로 불러온 내용을 확인한 뒤 다시 해 주세요.",
                    CalendarRuleException.SCHEDULE_CHANGED);
        }
        return schedule;
    }

    // 이 회원 줄을 잠근다. 이 트랜잭션이 끝날 때까지 같은 회원 줄을 잠그려는 다른 요청(라벨 지우기 등)은 기다린다
    private void lockUser(Long userId) {
        // findByIdForUpdate 는 줄을 잠그면서 읽어요. 결과는 쓰지 않고 잠그는 것이 목적이에요.
        // orElseThrow() 는 회원이 없으면 예외를 던져요. 로그인한 회원이라 보통은 일어나지 않아요.
        userRepository.findByIdForUpdate(userId).orElseThrow();
    }

}
