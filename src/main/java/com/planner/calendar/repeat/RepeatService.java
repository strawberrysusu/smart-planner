// ====================================================================================
// 이 파일 한눈에 보기: RepeatService.java
// ====================================================================================
// [한마디로]
// 반복 일정의 주방이에요. 식당에 "12월 1일 예약을 3일까지 매일 잡아 주세요"라는 주문이 오면
// 원래 잡힌 1일 예약을 남겨 두고, 2일과 3일 예약을 만든 뒤 세 건이 한 묶음임을 적어요.
//
// [사이트에서 언제 실행되나요]
// 일정 도구의 "반복 일정"을 열면 view, "반복 적용"을 누르면 create 가 불려요.
// 이미 만든 회차에서 "선택 범위 변경"을 누르거나 삭제를 확정하면 change 가 불려요.
//
// [앞뒤로 이어지는 파일]
// RepeatPanel.tsx(화면) → RepeatController(주문 접수) → 이 파일 → RepeatRule(날짜 계산),
// CalendarService(일정 한 건씩 처리), RepeatRepositories.java 안의 두 창구(회차와 처리 기록).
// 처음 읽을 때는 create 에서 시작해서 lock → earlier → load → plan → finish 순으로 따라가 보세요.
//
// [왜 필요한가요]
// 마지막 날에 자리가 없으면 앞의 날들까지 처음 상태로 돌려야 해요. 같은 주문이 두 번 도착해도
// 일정이 두 배로 늘면 안 돼요. 오래 열어 둔 창에서 다른 사람이 고친 내용을 덮어써도 안 되고요.
//
// [이 파일에 나오는 낯선 말]
// - 트랜잭션(@Transactional)은 여러 장부 작업을 한 묶음으로 처리해요. 도중에 여기서 쓰는 규칙 예외가
//   밖으로 나가면 앞에서 쓴 내용도 취소돼요. 이렇게 취소하는 일을 롤백이라고 해요.
// - 잠금(lock)은 다른 요청이 같은 장부 줄을 동시에 바꾸지 못하도록 차례를 기다리게 하는 장치예요.
// - 요청 번호(requestId)는 같은 부탁을 또 보냈는지, 버전(version)은 그사이 내용이 바뀌었는지 확인해요.
// - 회차(slot)는 반복 묶음 속의 한 자리예요. 1일 일정을 5일로 옮겨도 원래 첫 자리였음은 기억해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 반복 일정 코드가 모인 repeat 묶음이에요.
package com.planner.calendar.repeat;

// import 는 여기서 쓸 도구의 위치를 알려 줘요. java.time 은 날짜·시각 계산,
// MessageDigest 는 같은 입력을 알아보기 위한 요약값 계산, Letters 는 글자 검사를 맡아요.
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

// @Service 는 이 주방을 스프링이 준비해 다른 곳에서 부를 수 있게 해 달라는 표시예요.
@Service
public class RepeatService {
    public record Registration(String frequency, String until, List<Integer> weekdays,
                               Schedule.OccurrenceLabel occurrenceLabel) {
        public Registration(String frequency, String until, List<Integer> weekdays) {
            this(frequency, until, weekdays, null);
        }
    }
    // enum 은 선택지를 정해 두는 문법이에요. 범위는 이번만, 이번부터, 전체 중 하나예요.
    enum Scope { THIS, FOLLOWING, ALL }
    // 어떤 작업인지도 수정, 삭제 두 가지로 정해 둬요.
    enum Action { UPDATE, DELETE }
    // record 는 여러 값을 한 상자에 담아요. Create 는 요청 번호와 버전, 주기, 마지막 날, 요일을 받아요.
    // 예를 들어 매주 월·목이면 frequency 는 WEEKLY, weekdays 는 [1,4]예요.
    record Create(String requestId, String version, RepeatRule.Frequency frequency, String until, List<Integer> weekdays) {}
    // Change 에서 제목·날짜·시각을 보내지 않으면 그 항목은 그대로 둬요.
    record Change(String requestId, String version, Scope scope, Action action, String title, String date, String startTime) {}
    // 화면에 알려 줄 결과예요. 3회 중 2회만 고쳤다면 affected 는 2예요.
    record Result(int affected) {}
    // 화면에 보여 줄 현재 상태예요. count 는 남은 회차 수, following 은 선택한 회차부터 끝까지의 수예요.
    // originalDate 는 선택한 회차에 맨 처음 배정한 날이에요.
    record View(ScheduleResponse schedule, String version, RepeatRule.Frequency frequency, LocalDate until, String weekdays,
                int count, int following, LocalDate originalDate) {}
    // State 는 주방 안에서만 쓰는 상자예요. 선택한 일정, 묶음의 회차들, 화면용 설명을 함께 들고 다녀요.
    record State(Schedule selected, List<RepeatSlot> slots, View view) {}

    // calendar 는 일정 규칙을 처리해요. 나머지는 순서대로 일정·회원·회차·처리 기록을 찾는 창고 담당이에요.
    // private 은 여기서만 쓰고 final 은 한 번 받은 도구를 다른 것으로 바꾸지 않겠다는 뜻이에요.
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

    // missing 은 내 일정 중에 해당 번호가 없을 때 쓰는 404 신호예요. 다른 사람 소유여도 같은 답을 줘요.
    static CalendarRuleException missing() { return new CalendarRuleException(HttpStatus.NOT_FOUND,"일정을 찾을 수 없습니다."); }
    // conflict 는 409(현재 상태와 맞지 않아요) 신호예요. 화면이 다시 읽고 변경 범위를 확인해야 해요.
    static CalendarRuleException conflict() { return new CalendarRuleException(HttpStatus.CONFLICT,"일정이 바뀌었어요. 다시 불러온 뒤 범위를 확인해 주세요."); }

    // hash 는 긴 글을 일정한 길이의 값으로 바꿔요. 같은 글을 넣으면 같은 값이 나와서 비교하기 편해요.
    private static String hash(String text) {
        // 글자를 UTF-8 방식으로 바이트에 담고, SHA-256으로 계산한 32바이트를 16진수 64글자로 바꿔요.
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        // try 안의 계산에 필요한 알고리즘이 없을 때는 catch 에서 서버 쪽 문제로 알려요.
        catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    // 제목에 구분자가 들어갈 수 있어 각 값 앞에 길이를 붙인다. record.toString()은 요청 비교에 쓰지 않는다.
    // digest 는 요청의 여러 칸을 구분해 한 줄로 모은 뒤 hash 에 넘겨요.
    // Object... 는 값을 여러 개 받을 수 있다는 문법이에요. 글자 사이에 기호 하나만 두면 제목에도
    // 그 기호가 들어갈 수 있어요. 그래서 "공부"는 "2:공부"처럼 몇 칸인지 길이를 먼저 적어요.
    // Length-prefix each component (titles can contain delimiters). Never hash record.toString().
    static String digest(Object... values) {
        // var 는 오른쪽을 보고 자바가 자료형을 정해요. StringBuilder 는 글자를 이어 붙이는 도구예요.
        var b=new StringBuilder();
        // for 로 값을 하나씩 꺼내요. 값이 없으면(null) 길이 -1, 빈 글자라면 길이 0으로 구분해요.
        for (Object v:values) { String s=v==null ? "" : v.toString(); b.append(v==null ? -1 : s.length()).append(':').append(s); }
        return hash(b.toString());
    }

    // load 는 화면을 열 때와 실제로 고칠 때 모두 현재 상태를 읽는 곳이에요.
    // owner 는 로그인 회원 번호, id 는 선택한 일정 번호, write 는 변경을 앞두고 있는지예요.
    State load(Long owner, Long id, boolean write) {
        // 조건 ? A : B 는 조건이 맞으면 A, 아니면 B 예요. 바꿀 때만 해당 일정 줄을 잠가요.
        // orElseThrow 는 찾는 값이 없으면 missing 이 만드는 예외를 던져서 여기서 멈추라는 뜻이에요.
        Schedule s=(write ? schedules.findByIdAndUserIdForUpdate(id,owner) : schedules.findByIdAndUserId(id,owner)).orElseThrow(RepeatService::missing);
        // 선택한 일정이 이미 어느 반복 묶음에 들어 있는지 물어봐요.
        var key=slots.series(id,owner);
        // 묶음이 없으면 한 건짜리예요. 반복 정보는 비우고 그 일정 번호와 수정 횟수로 버전을 만들어요.
        if (key.isEmpty()) return new State(s,List.of(),new View(ScheduleResponse.from(s), digest("single",id,s.getRevision()), null,null,"",1,1,s.getScheduleDate()));
        // 묶음이면 원래 날짜순으로 회차를 읽어요. filter 는 조건에 맞는 회차만 남기고 findFirst 는 첫 건을 찾아요.
        // pivot 은 그중 사용자가 클릭했던 회차예요. 아래 화살표 -> 뒤에 찾는 조건이 있어요.
        var members=slots.members(key.get(),owner);
        var pivot=members.stream().filter(x->x.schedule.getId().equals(id)).findFirst().orElseThrow(RepeatService::missing);
        // 묶음 번호, 선택한 번호, 각 회차의 번호와 수정 횟수를 이어 붙여요. 한 회차만 달라져도 감지하려고 해요.
        var b=new StringBuilder("series:").append(key.get()).append(':').append(id);
        for (var x:members) b.append('/').append(x.schedule.getId()).append(':').append(x.schedule.getRevision());
        // indexOf 는 0부터 세요. 5개 중 세 번째를 골랐다면 5 - 2 = 3이 이번부터 끝까지의 수예요.
        return new State(s,members,new View(ScheduleResponse.from(s, true),hash(b.toString()),pivot.frequency,pivot.untilDate,pivot.weekdays,
                members.size(),members.size()-members.indexOf(pivot),pivot.slotDate));
    }

    // view 는 창구의 조회 요청을 받아요. 읽기 전용이라 잠금 없이 읽어 화면용 View 만 돌려줘요.
    @Transactional(readOnly=true) public View view(Long owner,Long id) { return load(owner,id,false).view(); }

    // lock 은 생성과 변경의 첫 관문이에요. 요청 번호를 검사하고 같은 회원의 작업은 줄을 세워요.
    User lock(Long owner,String key) {
        // matches 는 글자가 주어진 모양과 맞는지 봐요. [a-f0-9]{8}은 a~f 또는 숫자가 여덟 칸이라는 뜻이에요.
        // 번호가 없거나 8-4-4-4-12칸 형태가 다르면 400으로 거절해요.
        if (key==null || !key.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}")) throw RepeatRule.bad("올바른 요청 번호가 필요합니다.");
        // 회원 줄을 먼저 잠그면 두 요청이 동시에 "아직 처리 안 됨"이라고 결론 내리는 일을 막을 수 있어요.
        return users.findByIdForUpdate(owner).orElseThrow(RepeatService::missing);
    }

    // earlier 는 이 회원의 같은 요청 번호로 남긴 처리 기록이 있는지 확인해요.
    Result earlier(Long owner,String key,String digest) {
        var old=receipts.findByOwnerIdAndRequestKey(owner,key);
        // 처음이면 null 을 돌려줘요. 호출한 쪽은 다음 단계로 넘어가요.
        if (old.isEmpty()) return null;
        // 이미 쓴 번호에 다른 내용을 보냈다면 거절해요. 둘 다 같을 때만 지난번 건수를 그대로 알려 줘요.
        if (!old.get().digest.equals(digest)) throw conflict();
        return new Result(old.get().affected);
    }

    // finish 는 모든 회차 처리가 끝나면 기록을 남겨요. n 은 이번에 처리한 수예요.
    Result finish(User owner,String key,String digest,int n) {
        // 이미 100건이면 제일 오래된 기록을 찾아 지워요. ifPresent 는 값이 있을 때만 뒤의 일을 실행해요.
        if (receipts.countByOwnerId(owner.getId())>=100) receipts.findFirstByOwnerIdOrderByIdAsc(owner.getId()).ifPresent(receipts::delete);
        // 같은 번호로 다시 들어올 때 비교할 요약값과 건수를 저장하고 이번 결과도 돌려줘요.
        receipts.save(new RepeatReceipt(owner,key,digest,n));
        return new Result(n);
    }

    // create 는 원래 있던 한 일정에 반복을 설정해요. @Transactional 이 아래 전체를 한 묶음으로 처리해요.
    @Transactional public Result create(Long owner,Long id,Create req) {
        // 1단계. 회원 줄을 잠그고 지나치게 긴 요일 목록은 요약값을 만들기 전에 돌려보내요.
        User user=lock(owner,req.requestId());
        if (req.weekdays()!=null && req.weekdays().size()>7) throw RepeatRule.bad("요일이 너무 많아요.");
        // 2단계. 같은 요청의 재전송이라면 앞서 성공한 결과로 끝내요. 이전 결과부터 보는 이유는
        // 성공한 뒤에는 이미 반복이 생겨 있어서 아래 검사를 그대로 다시 하면 실패하기 때문이에요.
        String fingerprint=digest("create",id,req.version(),req.frequency(),req.until(),req.weekdays());
        var old=earlier(owner,req.requestId(),fingerprint); if(old!=null) return old;
        // 3단계. 아직 반복이 없고, 화면에서 보았을 때와 버전이 같아야 진행해요. ! 는 참과 거짓을 뒤집어요.
        var state=load(owner,id,true);
        if(!state.slots().isEmpty() || !state.view().version().equals(req.version())) throw conflict();
        // 4단계. 원본과 원하는 조건을 주면 plan 이 원본 날짜를 포함한 전체 날짜 목록을 만들어요.
        Schedule source=state.selected();
        var plan=RepeatRule.plan(source.getScheduleDate(),req.frequency(),req.until(),req.weekdays());
        var label = source.getOccurrenceLabel();
        if (label == null) label = calendar.occurrenceLabelForDate(owner, source.getScheduleDate());
        savePlan(user, source, req.frequency(), plan, label);
        return finish(user,req.requestId(),fingerprint,plan.dates().size());
    }

    // 원본과 회차 전체를 한 트랜잭션에 넣어요. 한 건이라도 실패하면 원본도 남지 않아요.
    @Transactional
    public CalendarService.Created register(Long owner, ScheduleInput input, String key, Registration rule) {
        if (rule == null || rule.frequency() == null) throw RepeatRule.bad("반복 주기를 선택해 주세요.");
        RepeatRule.Frequency frequency;
        try { frequency = RepeatRule.Frequency.valueOf(rule.frequency()); }
        catch (IllegalArgumentException e) { throw RepeatRule.bad("반복 주기를 확인해 주세요."); }
        var plan = RepeatRule.plan(input.date(), frequency, rule.until(), rule.weekdays());
        User user = lock(owner, key);
        var details = input.details() == null ? new Schedule.Details(null, null, null, null, null) : input.details();
        String fingerprint = digest("register", input.date(), input.endDate(), input.startTime(), input.endTime(),
                input.title(), input.remindMinutes(), input.privateToMe(), details.memo(), details.memoShared(),
                details.address(), details.meetingUrl(), details.eventColor(), frequency, plan.until(), plan.weekdayText());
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
        // 같은 키의 다른 요청이나 만료된 영수증으로 기존 원본에 회차를 다시 붙이지 않아요.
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
        // 첫날은 원래 있던 일정을 쓰고 다른 날만 새로 만들어요.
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
            // 원본에도 회차 표를 붙여요. 모든 회차의 묶음 번호는 원본의 id 로 같아요.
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

    // change 는 선택한 회차를 기준으로 한 건, 이번부터 또는 전체를 수정하거나 삭제해요.
    // 예를 들어 1~4일 중 2일에서 이번부터 삭제하면 2·3·4일 세 건이 휴지통으로 가요.
    @Transactional public Result change(Long owner,Long id,Change req) {
        // create 와 마찬가지로 같은 회원의 작업을 줄 세우고 이미 처리한 요청이라면 결과만 돌려줘요.
        User user=lock(owner,req.requestId());
        String fingerprint=digest("change",id,req.version(),req.scope(),req.action(),req.title(),req.date(),req.startTime());
        var old=earlier(owner,req.requestId(),fingerprint); if(old!=null) return old;
        // 지금 반복 묶음이 있어야 하며 버전도 맞아야 해요. 묶음의 다른 회차가 바뀌어도 멈춰요.
        var state=load(owner,id,true);
        if(state.slots().isEmpty() || !state.view().version().equals(req.version())) throw conflict();
        // 범위나 작업 종류 없이 일괄 변경하지 않아요. throw 는 문제를 알리고 지금 일을 멈추는 문법이에요.
        if(req.scope()==null || req.action()==null) throw RepeatRule.bad("작업과 적용 범위를 선택해 주세요.");
        // 바꿀 제목은 다듬고, 날짜와 시각은 계산할 수 있는 값으로 읽어요.
        String title=req.title()==null ? null : Letters.clean(req.title());
        LocalDate date=DateTexts.parseDate(req.date()); LocalTime time=DateTexts.parseTime(req.startTime());
        // 안 보낸 칸은 괜찮아요. 보냈는데 읽을 수 없는 값이거나 제목에 보이는 글자가 없거나 50자가 넘으면 거절해요.
        if ((req.date()!=null && date==null) || (req.startTime()!=null && time==null) ||
                (title!=null && (!Letters.hasVisible(title) || Letters.count(title)>50))) throw RepeatRule.bad("날짜, 시각 또는 제목(1~50자)을 확인해 주세요.");
        // patch 는 바꿀 항목이 있는지를 나타내는 참·거짓 값이에요. 수정에는 필요하고 삭제에는 없어야 해요.
        boolean patch=title!=null || date!=null || time!=null;
        if ((req.action()==Action.UPDATE)!=patch) throw RepeatRule.bad("변경할 항목을 입력해 주세요. 삭제에는 변경 내용을 넣지 않습니다.");
        // 2일을 5일로 옮기면 delta 는 +3이에요. 함께 옮길 3일 일정도 같은 3일만큼 밀려 6일이 돼요.
        long delta=date==null ? 0 : ChronoUnit.DAYS.between(state.selected().getScheduleDate(),date);
        var pivotStart = state.selected().getStartAt();
        var anchor = time == null ? null : pivotStart.toLocalDate().plusDays(delta).atTime(time);
        int n=0;
        // 개별 회차를 옮겨도 ‘이번부터’의 기준은 최초 회차 순서다.
        // 대상 회차를 고를 때는 원래 순서를 쓰되, 실제 장부에 적을 순서는 별도 목록에 준비해요.
        // FOLLOWING uses immutable slot order, not a date changed by the ordinary editor.
        var ordered = new ArrayList<>(state.slots());
        // 이동할 날짜의 자리를 먼저 비워야 일시적으로 하루 한도를 넘지 않는다.
        // 1일·2일 일정을 하루씩 뒤로 옮길 때 2일이 꽉 차 있다면 2일 것을 3일로 먼저 보내야 자리가 나요.
        // Move away from the destination first, so adjacent full days do not spuriously hit the 50/day cap.
        if (delta != 0) {
            // 현재 날짜를 비교하는 기준을 만들고, 뒤로 옮기면 늦은 날부터, 앞으로 당기면 이른 날부터 처리해요.
            Comparator<RepeatSlot> byDay = Comparator.comparing(slot -> slot.schedule.getScheduleDate());
            ordered.sort(delta > 0 ? byDay.reversed() : byDay);
        }
        // 회차를 하나씩 살펴봐요. continue 를 만나면 나머지 줄은 건너뛰고 다음 회차로 넘어가요.
        for(var x:ordered) {
            Schedule s=x.schedule;
            // THIS 는 선택과 다른 번호를, FOLLOWING 은 원래 날짜가 기준보다 앞선 회차를 건너뛰어요.
            // ALL 은 둘 다 해당하지 않으니 목록에 있는 회차를 모두 처리해요.
            if(req.scope()==Scope.THIS && !id.equals(s.getId()) || req.scope()==Scope.FOLLOWING && x.slotDate.isBefore(state.view().originalDate())) continue;
            // 삭제도 수정도 일반 달력과 같은 서비스를 이용해요. 한 건이 끝날 때마다 n++ 로 수를 하나 늘려요.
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
        // 모두 성공하면 처리 기록을 저장해요. 도중에 규칙 위반 예외가 나면 부분 변경은 남지 않아요.
        return finish(user,req.requestId(),fingerprint,n);
    }

    // shift 는 기존 일정 s 를 기준으로 새 날짜와 시각을 넣은 주문서(ScheduleInput)를 만들어요.
    // 예를 들어 밤 11시부터 다음 날 1시까지는 두 시간이에요. 오전 10시 15분으로 옮기면 낮 12시 15분에 끝나요.
    // Move each occurrence by its own duration; leave reminder, privacy and other untouched fields alone.
    private static ScheduleInput shift(Schedule s,LocalDate day,LocalTime newTime,String title) {
        // 여러 건을 옮길 때 끝쪽 날짜가 지원 범위 밖으로 나갈 수도 있어 회차마다 확인해요.
        if(DateTexts.parseDate(day.toString())==null) throw RepeatRule.bad("옮긴 날짜가 지원 범위를 벗어납니다.");
        // 새 시각이 없으면 기존 시작 시각을 써요. 끝 날짜가 명시돼 있으면 며칠 차이인지도 옮겨요.
        LocalTime start=newTime==null?s.getStartTime():newTime;
        LocalDate endDay=s.getEndDate()==null?null:day.plusDays(ChronoUnit.DAYS.between(s.getScheduleDate(),s.getEndDate()));
        LocalTime end=s.getEndTime();
        // 끝 시각을 알고 시작 시각을 바꿀 때만 길이를 다시 계산해요.
        if(end!=null && newTime!=null) {
            // 끝 날짜가 따로 없는데 끝 시각이 더 이르면 원래 다음 날에 끝났다는 뜻이에요.
            LocalDate oldEnd=s.getEndDate()!=null ? s.getEndDate() : s.getScheduleDate().plusDays(end.isBefore(s.getStartTime())?1:0);
            // Duration 은 두 시점 사이의 시간 길이예요. 새 시작 시점에 그 길이를 더해서 새 끝 시각을 구해요.
            Duration duration=Duration.between(s.getScheduleDate().atTime(s.getStartTime()),oldEnd.atTime(end));
            var moved=day.atTime(start).plus(duration); end=moved.toLocalTime();
            // 끝 날짜가 따로 적힌 일정이라면 바뀐 끝 날짜도 맞춰 줘요.
            if(endDay!=null) endDay=moved.toLocalDate();
        }
        // 제목을 안 보냈으면 기존 제목을 쓰고 기본 알림과 나만 보기 설정도 그대로 담아요.
        var details = new Schedule.Details(s.getMemo(), s.isMemoShared(), s.getAddress(), s.getMeetingUrl(), s.getEventColor());
        return new ScheduleInput(day, endDay, start, end, title == null ? s.getTitle() : title,
                s.getRemindMinutes(), s.isPrivateToMe(), details, null, s.isAllDay() && start.equals(LocalTime.MIDNIGHT));
    }
}
