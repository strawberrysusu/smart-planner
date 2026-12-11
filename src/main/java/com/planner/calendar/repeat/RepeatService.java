package com.planner.calendar.repeat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.planner.calendar.*;
import com.planner.calendar.CalendarResponses.ScheduleResponse;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.common.Letters;
import com.planner.user.User;
import com.planner.user.UserRepository;

@Service
class RepeatService {
    enum Scope { THIS, FOLLOWING, ALL }
    enum Action { UPDATE, DELETE }
    record Create(String requestId, String version, RepeatRule.Frequency frequency, String until, List<Integer> weekdays) {}
    record Change(String requestId, String version, Scope scope, Action action, String title, String date, String startTime) {}
    record Result(int affected) {}
    record View(ScheduleResponse schedule, String version, RepeatRule.Frequency frequency, LocalDate until, String weekdays,
                int count, int following, LocalDate originalDate) {}
    private record State(Schedule selected, List<RepeatSlot> slots, View view) {}

    private final CalendarService calendar;
    private final ScheduleRepository schedules;
    private final UserRepository users;
    private final RepeatSlots slots;
    private final RepeatReceipts receipts;
    RepeatService(CalendarService calendar, ScheduleRepository schedules, UserRepository users, RepeatSlots slots, RepeatReceipts receipts) {
        this.calendar=calendar; this.schedules=schedules; this.users=users; this.slots=slots; this.receipts=receipts;
    }
    private static CalendarRuleException missing() { return new CalendarRuleException(HttpStatus.NOT_FOUND,"일정을 찾을 수 없습니다."); }
    private static CalendarRuleException conflict() { return new CalendarRuleException(HttpStatus.CONFLICT,"일정이 바뀌었어요. 다시 불러온 뒤 범위를 확인해 주세요."); }
    private static String hash(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    // Length-prefix each component (titles can contain delimiters). Never hash record.toString().
    private static String digest(Object... values) {
        var b=new StringBuilder();
        for (Object v:values) { String s=v==null ? "" : v.toString(); b.append(v==null ? -1 : s.length()).append(':').append(s); }
        return hash(b.toString());
    }
    private State load(Long owner, Long id, boolean write) {
        Schedule s=(write ? schedules.findByIdAndUserIdForUpdate(id,owner) : schedules.findByIdAndUserId(id,owner)).orElseThrow(RepeatService::missing);
        var key=slots.series(id,owner);
        if (key.isEmpty()) return new State(s,List.of(),new View(ScheduleResponse.from(s), digest("single",id,s.getRevision()), null,null,"",1,1,s.getScheduleDate()));
        var members=slots.members(key.get(),owner);
        var pivot=members.stream().filter(x->x.schedule.getId().equals(id)).findFirst().orElseThrow(RepeatService::missing);
        var b=new StringBuilder("series:").append(key.get()).append(':').append(id);
        for (var x:members) b.append('/').append(x.schedule.getId()).append(':').append(x.schedule.getRevision());
        return new State(s,members,new View(ScheduleResponse.from(s),hash(b.toString()),pivot.frequency,pivot.untilDate,pivot.weekdays,
                members.size(),members.size()-members.indexOf(pivot),pivot.slotDate));
    }
    @Transactional(readOnly=true) public View view(Long owner,Long id) { return load(owner,id,false).view(); }
    private User lock(Long owner,String key) {
        if (key==null || !key.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}")) throw RepeatRule.bad("올바른 요청 번호가 필요합니다.");
        return users.findByIdForUpdate(owner).orElseThrow(RepeatService::missing);
    }
    private Result earlier(Long owner,String key,String digest) {
        var old=receipts.findByOwnerIdAndRequestKey(owner,key);
        if (old.isEmpty()) return null;
        if (!old.get().digest.equals(digest)) throw conflict();
        return new Result(old.get().affected);
    }
    private Result finish(User owner,String key,String digest,int n) {
        if (receipts.countByOwnerId(owner.getId())>=100) receipts.findFirstByOwnerIdOrderByIdAsc(owner.getId()).ifPresent(receipts::delete);
        receipts.save(new RepeatReceipt(owner,key,digest,n));
        return new Result(n);
    }
    @Transactional public Result create(Long owner,Long id,Create req) {
        User user=lock(owner,req.requestId());
        if (req.weekdays()!=null && req.weekdays().size()>7) throw RepeatRule.bad("요일이 너무 많아요.");
        String fingerprint=digest("create",id,req.version(),req.frequency(),req.until(),req.weekdays());
        var old=earlier(owner,req.requestId(),fingerprint); if(old!=null) return old;
        var state=load(owner,id,true);
        if(!state.slots().isEmpty() || !state.view().version().equals(req.version())) throw conflict();
        Schedule source=state.selected();
        var plan=RepeatRule.plan(source.getScheduleDate(),req.frequency(),req.until(),req.weekdays());
        for(LocalDate date:plan.dates()) {
            Schedule row=source;
            if(!date.equals(source.getScheduleDate())) {
                row=calendar.createSchedule(owner,shift(source,date,null,null),null).schedule();
                row.applyDetails(new Schedule.Details(source.getMemo(),source.isMemoShared(),source.getAddress(),source.getMeetingUrl(),source.getEventColor()));
            }
            slots.save(new RepeatSlot(row,id,date,req.frequency(),plan));
        }
        return finish(user,req.requestId(),fingerprint,plan.dates().size());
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
        int n=0;
        // FOLLOWING uses immutable slot order, not a date changed by the ordinary editor.
        var ordered = new ArrayList<>(state.slots());
        // Move away from the destination first, so adjacent full days do not spuriously hit the 50/day cap.
        if (delta != 0) {
            Comparator<RepeatSlot> byDay = Comparator.comparing(slot -> slot.schedule.getScheduleDate());
            ordered.sort(delta > 0 ? byDay.reversed() : byDay);
        }
        for(var x:ordered) {
            Schedule s=x.schedule;
            if(req.scope()==Scope.THIS && !id.equals(s.getId()) || req.scope()==Scope.FOLLOWING && x.slotDate.isBefore(state.view().originalDate())) continue;
            if(req.action()==Action.DELETE) calendar.deleteSchedule(owner,s.getId(),s.getRevision());
            else calendar.updateSchedule(owner,s.getId(),s.getRevision(),shift(s,s.getScheduleDate().plusDays(delta),time,title));
            n++;
        }
        return finish(user,req.requestId(),fingerprint,n);
    }
    // Move each occurrence by its own duration; leave reminder, privacy and other untouched fields alone.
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
        return new ScheduleInput(day,endDay,start,end,title==null?s.getTitle():title,s.getRemindMinutes(),s.isPrivateToMe());
    }
}
