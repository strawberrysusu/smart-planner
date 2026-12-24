package com.planner.calendar.repeat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.planner.calendar.*;
import com.planner.calendar.CalendarResponses.ScheduleResponse;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.common.Letters;
import com.planner.config.TimeConfig;
import com.planner.user.User;
import com.planner.user.UserRepository;

@Service
public class RepeatService {
    public record Registration(String frequency, String until, List<Integer> weekdays,
                               Schedule.OccurrenceLabel occurrenceLabel, Integer interval, Integer monthDay,
                               List<String> dates, Integer count) {
        public Registration(String frequency, String until, List<Integer> weekdays) {
            this(frequency, until, weekdays, null, null, null, null, null);
        }
        public Registration(String frequency, String until, List<Integer> weekdays, Schedule.OccurrenceLabel occurrenceLabel) {
            this(frequency, until, weekdays, occurrenceLabel, null, null, null, null);
        }
    }
    enum Scope { THIS, FOLLOWING, ALL }
    enum Action { UPDATE, DELETE }
    record Create(String requestId, String version, RepeatRule.Frequency frequency, String until, List<Integer> weekdays,
                  Integer interval, Integer monthDay, List<String> dates, Integer count) {
        Create(String requestId, String version, RepeatRule.Frequency frequency, String until, List<Integer> weekdays) {
            this(requestId, version, frequency, until, weekdays, null, null, null, null);
        }
    }
    record Change(String requestId, String version, Scope scope, Action action, String title, String date, String startTime) {}
    record Result(int affected) {}
    record View(ScheduleResponse schedule, String version, RepeatRule.Frequency frequency, LocalDate until, String weekdays,
                int count, int following, LocalDate originalDate, int interval, Integer monthDay, List<String> dates) {}
    record State(Schedule selected, List<RepeatSlot> slots, View view) {}

    private final CalendarService calendar;
    private final ScheduleRepository schedules;
    private final UserRepository users;
    private final RepeatSlots slots;
    private final RepeatReceipts receipts;
    private final ApplicationEventPublisher events;
    RepeatService(CalendarService calendar, ScheduleRepository schedules, UserRepository users, RepeatSlots slots, RepeatReceipts receipts,
            ApplicationEventPublisher events) {
        this.calendar=calendar; this.schedules=schedules; this.users=users; this.slots=slots; this.receipts=receipts; this.events=events;
    }

    static CalendarRuleException missing() { return new CalendarRuleException(HttpStatus.NOT_FOUND,"일정을 찾을 수 없습니다."); }
    static CalendarRuleException conflict() { return new CalendarRuleException(HttpStatus.CONFLICT,"일정이 바뀌었어요. 다시 불러온 뒤 범위를 확인해 주세요."); }

    private static String hash(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    // 제목에 구분자가 들어갈 수 있어 각 값 앞에 길이를 붙인다. record.toString()은 요청 비교에 쓰지 않는다.
    static String digest(Object... values) {
        var b=new StringBuilder();
        for (Object v:values) { String s=v==null ? "" : v.toString(); b.append(v==null ? -1 : s.length()).append(':').append(s); }
        return hash(b.toString());
    }

    State load(Long owner, Long id, boolean write) {
        Schedule s=(write ? schedules.findByIdAndUserIdForUpdate(id,owner) : schedules.findByIdAndUserId(id,owner)).orElseThrow(RepeatService::missing);
        var key=slots.series(id,owner);
        if (key.isEmpty()) return new State(s,List.of(),new View(ScheduleResponse.from(s), digest("single",id,s.getRevision()), null,null,"",1,1,s.getScheduleDate(),1,null,List.of()));
        var members=slots.members(key.get(),owner);
        var pivot=members.stream().filter(x->x.schedule.getId().equals(id)).findFirst().orElseThrow(RepeatService::missing);
        var b=new StringBuilder("series:").append(key.get()).append(':').append(id);
        for (var x:members) b.append('/').append(x.schedule.getId()).append(':').append(x.schedule.getRevision());
        return new State(s,members,new View(ScheduleResponse.from(s, true),hash(b.toString()),pivot.frequency,pivot.untilDate,pivot.weekdays,
                members.size(),members.size()-members.indexOf(pivot),pivot.slotDate,pivot.intervalCount,pivot.monthDay,
                splitDates(pivot.customDates)));
    }

    private static List<String> splitDates(String text) {
        if (text == null || text.isBlank()) return List.of();
        return List.of(text.split(","));
    }

    @Transactional(readOnly=true) public View view(Long owner,Long id) { return load(owner,id,false).view(); }

    User lock(Long owner,String key) {
        if (key==null || !key.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}")) throw RepeatRule.bad("올바른 요청 번호가 필요합니다.");
        return users.findByIdForUpdate(owner).orElseThrow(RepeatService::missing);
    }

    Result earlier(Long owner,String key,String digest) {
        var old=receipts.findByOwnerIdAndRequestKey(owner,key);
        if (old.isEmpty()) return null;
        if (!old.get().digest.equals(digest)) throw conflict();
        return new Result(old.get().affected);
    }

    Result finish(User owner,String key,String digest,int n) {
        if (receipts.countByOwnerId(owner.getId())>=100) receipts.findFirstByOwnerIdOrderByIdAsc(owner.getId()).ifPresent(receipts::delete);
        receipts.save(new RepeatReceipt(owner,key,digest,n));
        return new Result(n);
    }

    @Transactional public Result create(Long owner,Long id,Create req) {
        User user=lock(owner,req.requestId());
        if (req.weekdays()!=null && req.weekdays().size()>7) throw RepeatRule.bad("요일이 너무 많아요.");
        String fingerprint=digest("create",id,req.version(),req.frequency(),req.until(),req.weekdays());
        if (req.interval()!=null && req.interval()!=1) fingerprint=digest(fingerprint,"interval",req.interval());
        if (req.monthDay()!=null) fingerprint=digest(fingerprint,"monthDay",req.monthDay());
        if (req.dates()!=null && !req.dates().isEmpty()) fingerprint=digest(fingerprint,"dates",String.join(",",req.dates()));
        if (req.count()!=null) fingerprint=digest(fingerprint,"count",req.count());
        var old=earlier(owner,req.requestId(),fingerprint); if(old!=null) return old;
        var state=load(owner,id,true);
        if(!state.slots().isEmpty() || !state.view().version().equals(req.version())) throw conflict();
        Schedule source=state.selected();
        var plan=RepeatRule.plan(source.getScheduleDate(),req.frequency(),req.until(),req.weekdays(),
                req.interval(),req.monthDay(),req.dates(),req.count());
        var label = source.getOccurrenceLabel();
        if (label == null) label = calendar.occurrenceLabelForDate(owner, source.getScheduleDate());
        savePlan(user, source, req.frequency(), plan, label);
        return finish(user,req.requestId(),fingerprint,plan.dates().size());
    }

    @Transactional
    public CalendarService.Created register(Long owner, ScheduleInput input, String key, Registration rule) {
        if (rule == null || rule.frequency() == null) throw RepeatRule.bad("반복 주기를 선택해 주세요.");
        RepeatRule.Frequency frequency;
        try { frequency = RepeatRule.Frequency.valueOf(rule.frequency()); }
        catch (IllegalArgumentException e) { throw RepeatRule.bad("반복 주기를 확인해 주세요."); }
        var plan = RepeatRule.plan(input.date(), frequency, rule.until(), rule.weekdays(),
                rule.interval(), rule.monthDay(), rule.dates(), rule.count());
        User user = lock(owner, key);
        var details = input.details() == null ? new Schedule.Details(null, null, null, null, null) : input.details();
        String fingerprint = digest("register", input.date(), input.endDate(), input.startTime(), input.endTime(),
                input.title(), input.remindMinutes(), input.privateToMe(), details.memo(), details.memoShared(),
                details.address(), details.meetingUrl(), details.eventColor(), frequency, plan.until(), plan.weekdayText());
        // 새 규칙 항목은 기본값이 아니거나 예전 요청에 없던 경우에만 지문에 더해 기존 재시도 지문을 유지한다.
        if (Boolean.TRUE.equals(details.important())) fingerprint = digest(fingerprint, "important");
        if (input.teamIds() != null) fingerprint = digest(fingerprint, "teams", input.teamIds().toString());
        if (plan.interval() != 1) fingerprint = digest(fingerprint, "interval", plan.interval());
        if (frequency == RepeatRule.Frequency.MONTHLY && !plan.monthDay().equals(input.date().getDayOfMonth())) {
            fingerprint = digest(fingerprint, "monthDay", plan.monthDay());
        }
        if (frequency == RepeatRule.Frequency.CUSTOM) {
            fingerprint = digest(fingerprint, "dates", plan.customDates().stream().map(LocalDate::toString).collect(java.util.stream.Collectors.joining(",")));
        }
        // 기존 요청의 재시도 지문은 유지하고, 같은 시간의 명시적 시간 일정만 구별한다.
        if (!input.allDay() && Schedule.resolveAllDay(null, input.startTime(), input.endTime())) {
            fingerprint = digest(fingerprint, "timed");
        }
        var requested = rule.occurrenceLabel();
        if (requested != null) {
            fingerprint = digest(fingerprint, requested.labelId(), requested.customName(), requested.customColor());
        }
        var previous = earlier(owner, key, fingerprint);
        var result = calendar.createSchedule(owner, input, key);
        if (result.created() != (previous == null)) throw conflict();
        if (result.created()) {
            var label = requested == null ? calendar.occurrenceLabelForDate(owner, input.date())
                    : calendar.resolveOccurrenceLabel(owner, requested);
            savePlan(user, result.schedule(), frequency, plan, label);
            finish(user, key, fingerprint, plan.dates().size());
        }
        return result;
    }

    private void savePlan(User user, Schedule source, RepeatRule.Frequency frequency, RepeatRule.Plan plan,
                          Schedule.OccurrenceLabel label) {
        for(LocalDate date:plan.dates()) {
            Schedule row=source;
            if(!date.equals(source.getScheduleDate())) {
                var start = recurringStart(source.getStartAt(), date, user.zone());
                if (source.isAllDay()) start = date.atStartOfDay();
                row = calendar.createOccurrence(user.getId(), shift(source, start.toLocalDate(), start.toLocalTime(), null), null).schedule();
                events.publishEvent(new ScheduleRepeated(source.getId(), row));
            }
            row.setOccurrenceLabel(label);
            calendar.fixReward(user.getId(), row);
            slots.save(new RepeatSlot(row,source.getId(),date,frequency,plan));
        }
    }

    // 회차 날짜는 서울 기준으로 입력한다. 서머타임 전환 시 현지 시각을 유지하도록 회원 시간대에서 날짜를 더한다.
    static LocalDateTime recurringStart(LocalDateTime anchor, LocalDate slot, ZoneId zone) {
        long days = ChronoUnit.DAYS.between(anchor.toLocalDate(), slot);
        return anchor.atZone(TimeConfig.ZONE).withZoneSameInstant(zone).plusDays(days)
                .withZoneSameInstant(TimeConfig.ZONE).toLocalDateTime();
    }

    static LocalDateTime relativeStart(LocalDateTime anchor, LocalDateTime pivot, LocalDateTime row, ZoneId zone) {
        var first = pivot.atZone(TimeConfig.ZONE).withZoneSameInstant(zone).toLocalDate();
        var other = row.atZone(TimeConfig.ZONE).withZoneSameInstant(zone).toLocalDate();
        return recurringStart(anchor, anchor.toLocalDate().plusDays(ChronoUnit.DAYS.between(first, other)), zone);
    }

    @Transactional public Result change(Long owner,Long id,Change req) {
        User user=lock(owner,req.requestId());
        String fingerprint=digest("change",id,req.version(),req.scope(),req.action(),req.title(),req.date(),req.startTime());
        var old=earlier(owner,req.requestId(),fingerprint); if(old!=null) return old;
        var state=load(owner,id,true);
        if(state.slots().isEmpty() || !state.view().version().equals(req.version())) throw conflict();
        if(req.scope()==null || req.action()==null) throw RepeatRule.bad("작업과 적용 범위를 선택해 주세요.");
        String title=req.title()==null ? null : Letters.clean(req.title());
        LocalDate date=DateTexts.parseDate(req.date()); LocalTime time=DateTexts.parseTime(req.startTime());
        if ((req.date()!=null && date==null) || (req.startTime()!=null && time==null) ||
                (title!=null && (!Letters.hasVisible(title) || Letters.count(title)>50))) throw RepeatRule.bad("날짜, 시각 또는 제목(1~50자)을 확인해 주세요.");
        boolean patch=title!=null || date!=null || time!=null;
        if ((req.action()==Action.UPDATE)!=patch) throw RepeatRule.bad("변경할 항목을 입력해 주세요. 삭제에는 변경 내용을 넣지 않습니다.");
        long delta=date==null ? 0 : ChronoUnit.DAYS.between(state.selected().getScheduleDate(),date);
        var pivotStart = state.selected().getStartAt();
        var anchor = time == null ? null : pivotStart.toLocalDate().plusDays(delta).atTime(time);
        int n=0;
        // 개별 회차를 옮겨도 ‘이번부터’의 기준은 최초 회차 순서다.
        var ordered = new ArrayList<>(state.slots());
        // 이동할 날짜의 자리를 먼저 비워야 일시적으로 하루 한도를 넘지 않는다.
        if (delta != 0) {
            Comparator<RepeatSlot> byDay = Comparator.comparing(slot -> slot.schedule.getScheduleDate());
            ordered.sort(delta > 0 ? byDay.reversed() : byDay);
        }
        for(var x:ordered) {
            Schedule s=x.schedule;
            if(req.scope()==Scope.THIS && !id.equals(s.getId()) || req.scope()==Scope.FOLLOWING && x.slotDate.isBefore(state.view().originalDate())) continue;
            if(req.action()==Action.DELETE) calendar.deleteSchedule(owner,s.getId(),s.getRevision());
            else {
                LocalDate day = s.getScheduleDate().plusDays(delta);
                LocalTime start = time;
                if ((time != null || delta != 0) && !s.isAllDay()) {
                    var moved = anchor == null ? recurringStart(s.getStartAt(), day, user.zone())
                            : relativeStart(anchor, pivotStart, s.getStartAt(), user.zone());
                    day = moved.toLocalDate();
                    start = moved.toLocalTime();
                }
                var input=shift(s,day,start,title);
                if(req.scope()==Scope.THIS) calendar.updateSchedule(owner,s.getId(),s.getRevision(),input);
                else calendar.updateInSeries(owner,s.getId(),s.getRevision(),input);
            }
            n++;
        }
        return finish(user,req.requestId(),fingerprint,n);
    }

    private static ScheduleInput shift(Schedule s,LocalDate day,LocalTime newTime,String title) {
        if(DateTexts.parseDate(day.toString())==null) throw RepeatRule.bad("옮긴 날짜가 지원 범위를 벗어납니다.");
        LocalTime start=newTime==null?s.getStartTime():newTime;
        LocalDate endDay=s.getEndDate()==null?null:day.plusDays(ChronoUnit.DAYS.between(s.getScheduleDate(),s.getEndDate()));
        LocalTime end=s.getEndTime();
        if(end!=null && newTime!=null) {
            LocalDate oldEnd=s.getEndDate()!=null ? s.getEndDate() : s.getScheduleDate().plusDays(end.isBefore(s.getStartTime())?1:0);
            Duration duration=Duration.between(s.getScheduleDate().atTime(s.getStartTime()),oldEnd.atTime(end));
            var moved=day.atTime(start).plus(duration); end=moved.toLocalTime();
            if(endDay!=null) endDay=moved.toLocalDate();
        }
        var details = new Schedule.Details(s.getMemo(), s.isMemoShared(), s.getAddress(), s.getMeetingUrl(), s.getEventColor(), s.isImportant());
        return new ScheduleInput(day, endDay, start, end, title == null ? s.getTitle() : title,
                s.getRemindMinutes(), s.isPrivateToMe(), details, null, s.isAllDay() && start.equals(LocalTime.MIDNIGHT),
                s.getTeamIds());
    }
}
