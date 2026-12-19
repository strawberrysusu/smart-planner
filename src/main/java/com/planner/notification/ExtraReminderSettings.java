package com.planner.notification;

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

@Service
class ExtraReminderSettings {
    record Settings(Integer primaryMinutes, List<Integer> extraMinutes, List<Integer> expiredMinutes) {}

    private final ScheduleRepository schedules;
    private final ExtraReminderRepository extras;
    private final Clock clock;

    ExtraReminderSettings(ScheduleRepository schedules, ExtraReminderRepository extras, Clock clock) {
        this.schedules = schedules;
        this.extras = extras;
        this.clock = clock;
    }

    private Schedule owned(Long user, Long id) {
        return schedules.findByIdAndUserIdForUpdate(id, user).orElseThrow(() ->
                new CalendarRuleException(HttpStatus.NOT_FOUND, "이 일정을 찾을 수 없어요."));
    }

    private Settings view(Schedule s) {
        LocalDateTime now = LocalDateTime.now(clock);
        var expired = Schedule.REMIND_CHOICES.stream()
                .filter(minutes -> !s.getStartAt().minusMinutes(minutes).isAfter(now)).toList();
        return new Settings(s.getRemindMinutes(), extras.findByScheduleIdOrderByMinutesDesc(s.getId())
                .stream().map(ExtraReminder::getMinutes).toList(), expired);
    }

    @Transactional
    public Settings list(Long user, Long id) { return view(owned(user, id)); }

    @org.springframework.context.event.EventListener
    public void restored(RemindersResumed event) {
        schedules.findById(event.scheduleId()).ifPresent(schedule -> {
            for (ExtraReminder rule : extras.findByScheduleIdOrderByMinutesDesc(schedule.getId())) {
                if (!schedule.getStartAt().minusMinutes(rule.getMinutes()).isAfter(event.at())) {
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
    @Transactional
    public Settings set(Long user, Long id, int minutes, boolean enabled) {
        Schedule s = owned(user, id);
        if (!Schedule.REMIND_CHOICES.contains(minutes)) {
            throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "지원하는 알림 시간을 선택해 주세요.");
        }
        if (!enabled) {
            extras.deleteByScheduleIdAndMinutes(id, minutes);
        } else if (!Integer.valueOf(minutes).equals(s.getRemindMinutes())
                && !extras.existsByScheduleIdAndMinutes(id, minutes)) {
            if (!s.getStartAt().minusMinutes(minutes).isAfter(LocalDateTime.now(clock))) {
                throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "이미 지난 알림 시각이에요. 더 짧은 시간을 선택해 주세요.");
            }
            extras.save(new ExtraReminder(s, minutes));
        }
        return view(s);
    }
}
