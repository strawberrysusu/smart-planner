// ====================================================================================
// 이 파일 한눈에 보기: ExtraReminderSettings.java
// ====================================================================================
// [무엇을 결정하나요?]
// '추가 알림' 화면에서 어느 칸에 체크를 보여 줄지, 방금 누른 칸을 바꿔도 되는지 정해요.
// 예를 들어 09시 회의가 있고 지금이 08시 40분이라면 10분 전(08시 50분)은 추가할 수 있어요.
// 30분 전(08시 30분)은 이미 지났으므로 화면에 "더 짧은 시간을 선택해 주세요"라고 알려요.
//
// [누가 누구를 부르나요?]
// 화면 → ExtraReminderController(요청을 받는 곳) → 이 파일(규칙 판단) → 두 저장소(DB 담당)로
// 이어져요. 일정에는 기본값 하나, ExtraReminder에는 추가로 고른 분 수가 한 줄씩 있어요.
// 실제로 종에 알림을 넣는 일은 ReminderService가 나중에 해요.
// 휴지통에서 복원하는 경우에는 TrashService가 보낸 소식이 아래 restored로 바로 들어와요.
//
// [같은 회의를 두 탭에서 열어 두면]
// 한 탭에서 하루 전, 다른 탭에서 10분 전을 누를 수 있어요. 한 번에 선택 한 건만 저장하고
// 같은 일정을 고치는 사람은 앞 작업이 끝날 때까지 기다리게 해요. 그래야 나중에 누른 탭에
// 아직 안 보이던 앞 탭의 선택까지 지워 버리는 일이 없어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

package com.planner.notification;

// import는 다른 파일에서 만든 도구를 가져와요. Schedule은 일정, Clock은 현재 시각을 읽는 시계예요.
import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepeated;
import com.planner.calendar.ScheduleRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// @Service를 보고 스프링이 이 일을 맡을 객체를 만들어 컨트롤러에 넣어 줘요.
@Service
class ExtraReminderSettings {
    record Settings(Integer primaryMinutes, List<Integer> extraMinutes, List<Integer> expiredMinutes) {}

    // 각 저장소와 시계를 이 객체 안에서만(private) 쓰고, 처음에 받은 걸 계속(final) 써요.
    private final ScheduleRepository schedules;
    private final ExtraReminderRepository extras;
    private final Clock clock;

    // 생성자는 스프링이 객체를 만들 때 불러요. this.schedules는 이 객체의 칸, 오른쪽은 받은 값이에요.
    ExtraReminderSettings(ScheduleRepository schedules, ExtraReminderRepository extras, Clock clock) {
        this.schedules = schedules;
        this.extras = extras;
        this.clock = clock;
    }

    // 이 회원(user)의 일정(id)을 찾고 그 줄을 잠가요. ForUpdate는 다른 변경과 순서를 맞추기 위해서예요.
    // 휴지통에 갔거나 남의 일정이면 같은 404(찾을 수 없음)로 답해요. 다른 사람의 일정인지 알려 주지 않아요.
    // orElseThrow는 찾았으면 일정을 꺼내고 없으면 예외를 던져요. () -> 뒤의 코드는 못 찾았을 때만 실행해요.
    private Schedule owned(Long user, Long id) {
        return schedules.findByIdAndUserIdForUpdate(id, user).orElseThrow(() ->
                new CalendarRuleException(HttpStatus.NOT_FOUND, "이 일정을 찾을 수 없어요."));
    }

    // 기본값과 추가 목록을 합쳐 화면용 답 하나를 만들어요. Desc는 큰 수부터라 하루 전이 10분 전보다 앞서요.
    // stream은 목록을 차례로 처리하게 해요. map에서 카드마다 ExtraReminder::getMinutes를 불러
    // 분 수만 꺼내고 toList로 다시 모아요. 예를 들어 카드 두 장이 [1440, 10]이 돼요.
    private Settings view(Schedule s) {
        LocalDateTime now = LocalDateTime.now(clock);
        var expired = Schedule.REMIND_CHOICES.stream()
                .filter(minutes -> !s.getStartAt().minusMinutes(minutes).isAfter(now)).toList();
        return new Settings(s.getRemindMinutes(), extras.findByScheduleIdOrderByMinutesDesc(s.getId())
                .stream().map(ExtraReminder::getMinutes).toList(), expired);
    }

    // 화면을 열면 owned로 내 일정인지 확인한 다음 그 결과를 view에 넘겨요.
    // @Transactional은 메서드의 DB 작업을 한 묶음으로 처리해요. 이 묶음이 끝날 때 일정 잠금도 풀려요.
    @Transactional
    public Settings list(Long user, Long id) { return view(owned(user, id)); }

    // 휴지통 복원 때 쓰는 별도 입구예요. @EventListener는 RemindersResumed라는 소식이 오면
    // 스프링이 이 메서드를 부르게 해요. 복원하는 쪽이 이미 같은 일정 줄을 잠그고 있어요.
    @org.springframework.context.event.EventListener
    public void restored(RemindersResumed event) {
        // The restoring caller already holds the parent lock and transaction.
        // ifPresent는 일정을 찾았을 때만 괄호 안의 일을 해요. -> 왼쪽 schedule이 찾은 일정이에요.
        schedules.findById(event.scheduleId()).ifPresent(schedule -> {
            // for (한 건 : 목록)은 이 일정에 달린 추가 알림을 하나씩 rule에 넣어 확인해요.
            for (ExtraReminder rule : extras.findByScheduleIdOrderByMinutesDesc(schedule.getId())) {
                // 시작 시각에서 분 수를 빼면 알릴 시각이에요. !는 판단을 뒤집어요. 따라서
                // '복원 시각보다 나중이 아니다'는 복원 시각과 같거나 더 이르다는 뜻이에요.
                if (!schedule.getStartAt().minusMinutes(rule.getMinutes()).isAfter(event.at())) {
                    // 해당 시작일과 시각만 건너뛰도록 적어요. 나중에 회의를 옮기면 다시 판단해요.
                    // DB에서 읽어 온 카드의 변경은 복원 작업이 끝날 때 JPA가 반영해요.
                    rule.skip(schedule);
                }
            }
        });
    }

    @org.springframework.context.event.EventListener
    public void repeated(ScheduleRepeated event) {
        Schedule copy = event.copy();
        LocalDateTime now = LocalDateTime.now(clock);
        for (ExtraReminder source : extras.findByScheduleIdOrderByMinutesDesc(event.sourceId())) {
            ExtraReminder rule = new ExtraReminder(copy, source.getMinutes());
            if (!copy.getStartAt().minusMinutes(source.getMinutes()).isAfter(now)) rule.skip(copy);
            extras.save(rule);
        }
    }

    // Each request changes a single offset. Two tabs adding different offsets do not overwrite each other.
    // 켜기와 끄기 모두 이 메서드로 들어와요. enabled가 true면 추가, false면 해제예요.
    // 실패하면 예외를 컨트롤러가 받아 화면에 이유를 알려 줘요.
    // Each request changes a single offset. Two tabs adding different offsets do not overwrite each other.
    @Transactional
    public Settings set(Long user, Long id, int minutes, boolean enabled) {
        Schedule s = owned(user, id);
        // Schedule이 정한 5, 10, 30, 60, 1440 중 하나인지 먼저 확인해요. 13은 400(잘못된 요청)이에요.
        if (!Schedule.REMIND_CHOICES.contains(minutes)) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "지원하는 알림 시간을 선택해 주세요.");
        }
        if (!enabled) {
            // 해제할 때는 해당 분 수의 추가 설정만 지워요. 시간이 지난 항목도 해제할 수 있어요.
            extras.deleteByScheduleIdAndMinutes(id, minutes);
        // } else if는 앞의 해제 조건이 아닌 경우예요. 기본 알림과 다르고(&&) 추가 목록에도
        // 없어야 새로 저장해요. Integer.valueOf로 감싸면 기본값이 null인 경우에도 비교할 수 있어요.
        } else if (!Integer.valueOf(minutes).equals(s.getRemindMinutes())
                && !extras.existsByScheduleIdAndMinutes(id, minutes)) {
            // 새로 추가할 때만 시간을 검사해요. 08시 50분에 09시 회의의 10분 전 알림을
            // 신청해도 이미 그 시각에 도달했으므로 거절해요. 이미 있던 걸 다시 누르면 여기까지 오지 않아요.
            if (!s.getStartAt().minusMinutes(minutes).isAfter(LocalDateTime.now(clock))) {
                throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "이미 지난 알림 시각이에요. 더 짧은 시간을 선택해 주세요.");
            }
            // 검사를 통과하면 새 카드 한 장을 만들어 저장소에 맡겨요.
            extras.save(new ExtraReminder(s, minutes));
        }
        // 한 건을 바꿔도 답은 전체 설정이에요. 중복이라 저장을 건너뛴 경우에도 현재 값을 돌려줘요.
        return view(s);
    }
}
