package com.planner.calendar.repeat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.calendar.CalendarController;
import com.planner.calendar.CalendarResponses.ScheduleRequest;
import com.planner.calendar.CalendarResponses.ScheduleResponse;
import com.planner.calendar.CalendarService;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.calendar.DateTexts;
import com.planner.calendar.Schedule;
import com.planner.calendar.repeat.RepeatService.Scope;

@Service
class OccurrenceEditService {
    record Edit(String requestId, String version, Scope scope, ScheduleRequest schedule,
                Schedule.OccurrenceLabel occurrenceLabel) {}
    private record Update(Long id, long revision, ScheduleInput input) {}

    private final RepeatService repeats;
    private final CalendarService calendar;

    OccurrenceEditService(RepeatService repeats, CalendarService calendar) {
        this.repeats = repeats;
        this.calendar = calendar;
    }

    @Transactional
    public ScheduleResponse edit(Long owner, Long id, Edit edit) {
        var user = repeats.lock(owner, edit.requestId());
        var request = edit.schedule();
        if (edit.scope() == null || request == null || request.revision() == null || request.privateToMe() == null) {
            throw RepeatRule.bad("적용 범위와 일정 정보를 다시 확인해 주세요.");
        }
        String fingerprint = fingerprint(id, edit);
        if (repeats.earlier(owner, edit.requestId(), fingerprint) != null) {
            return repeats.view(owner, id).schedule();
        }
        var state = repeats.load(owner, id, true);
        Schedule pivot = state.selected();
        if (state.slots().isEmpty() || !state.view().version().equals(edit.version())
                || pivot.getRevision() != request.revision()) {
            throw RepeatService.conflict();
        }
        CalendarController.validate(request);
        var input = CalendarController.inputOf(request, request.privateToMe());
        var label = edit.occurrenceLabel() == null ? null : calendar.resolveOccurrenceLabel(owner, edit.occurrenceLabel());
        long delta = ChronoUnit.DAYS.between(pivot.getScheduleDate(), input.date());
        var updates = new ArrayList<Update>();
        for (var slot : state.slots()) {
            Schedule row = slot.schedule;
            if (edit.scope() == Scope.THIS && !id.equals(row.getId())) continue;
            if (edit.scope() == Scope.FOLLOWING && slot.slotDate.isBefore(state.view().originalDate())) continue;
            updates.add(new Update(row.getId(), row.getRevision(), merge(row, pivot, input, delta, user.zone())));
        }
        if (delta != 0) {
            Comparator<Update> byDate = Comparator.comparing(u -> u.input().date());
            updates.sort(delta > 0 ? byDate.reversed() : byDate);
        }
        for (Update update : updates) {
            var saved = edit.scope() == Scope.THIS
                    ? calendar.updateSchedule(owner, update.id(), update.revision(), update.input())
                    : calendar.updateInSeries(owner, update.id(), update.revision(), update.input());
            if (edit.occurrenceLabel() != null) {
                saved.setOccurrenceLabel(label);
                calendar.fixReward(owner, saved);
            }
        }
        repeats.finish(user, edit.requestId(), fingerprint, updates.size());
        return ScheduleResponse.from(pivot, true);
    }

    private static String fingerprint(Long id, Edit edit) {
        var r = edit.schedule();
        var label = edit.occurrenceLabel();
        String fingerprint = RepeatService.digest("edit", id, edit.version(), edit.scope(), r.date(), r.endDate(), r.startTime(),
                r.endTime(), r.title(), r.remindMinutes(), r.privateToMe(), r.revision(), r.requestId(), r.memo(),
                r.memoShared(), r.address(), r.meetingUrl(), r.eventColor(), r.preventDuplicate(),
                label == null ? null : RepeatService.digest(label.labelId(), label.customName(), label.customColor()));
        if (r.teamIds() != null) fingerprint = RepeatService.digest(fingerprint, "teams", r.teamIds().toString());
        if (r.important() != null) fingerprint = RepeatService.digest(fingerprint, "important", r.important());
        return r.allDay() == null ? fingerprint : RepeatService.digest(fingerprint, r.allDay());
    }

    private static ScheduleInput merge(Schedule row, Schedule pivot, ScheduleInput input, long delta, java.time.ZoneId zone) {
        LocalDate day = row.getScheduleDate().plusDays(delta);
        if (DateTexts.parseDate(day.toString()) == null) throw RepeatRule.bad("옮긴 날짜가 지원 범위를 벗어납니다.");
        boolean toggleAllDay = pivot.isAllDay() != input.allDay();
        boolean allDay = toggleAllDay ? input.allDay() : row.isAllDay();
        LocalTime start = toggleAllDay ? input.startTime() : choose(row.getStartTime(), pivot.getStartTime(), input.startTime());
        LocalTime end = toggleAllDay ? input.endTime() : choose(row.getEndTime(), pivot.getEndTime(), input.endTime());
        LocalDate endDay = row.getEndDate() == null ? null : row.getEndDate().plusDays(delta);
        if (input.endDate() != null) {
            long span = ChronoUnit.DAYS.between(input.date(), input.endDate());
            boolean clearEnd = pivot.getEndTime() != null && input.endTime() == null;
            boolean timeChanged = !start.equals(row.getStartTime()) || !Objects.equals(end, row.getEndTime());
            if (span != spanOf(pivot) || toggleAllDay || clearEnd) {
                endDay = day.plusDays(span);
            } else if (endDay == null && timeChanged) {
                endDay = day.plusDays(spanOf(row));
            }
        }
        if (!allDay && !zone.equals(com.planner.config.TimeConfig.ZONE)) {
            var moved = start.equals(row.getStartTime()) && input.startTime().equals(pivot.getStartTime())
                    ? RepeatService.recurringStart(row.getStartAt(), day, zone)
                    : RepeatService.relativeStart(input.date().atTime(input.startTime()), pivot.getStartAt(), row.getStartAt(), zone);
            if (end != null) {
                long span = endDay == null ? (end.isBefore(start) ? 1 : 0) : ChronoUnit.DAYS.between(day, endDay);
                boolean replaceEnd = !Objects.equals(input.endTime(), pivot.getEndTime()) || toggleAllDay
                        || span != spanOf(row);
                var finish = replaceEnd
                        ? RepeatService.relativeStart(input.date().plusDays(span).atTime(end),
                                pivot.getStartAt(), row.getStartAt(), zone)
                        : RepeatService.recurringStart(row.getScheduleDate().plusDays(span).atTime(end),
                                day.plusDays(span), zone);
                end = finish.toLocalTime();
                if (endDay != null) endDay = finish.toLocalDate();
            }
            day = moved.toLocalDate();
            start = moved.toLocalTime();
        }
        var details = input.details();
        String memo = changed(pivot.getMemo(), details.memo());
        var patch = new Schedule.Details(memo, memoSharing(row, pivot, memo, details.memoShared()),
                changed(pivot.getAddress(), details.address()), changed(pivot.getMeetingUrl(), details.meetingUrl()),
                changed(pivot.getEventColor(), details.eventColor()),
                Objects.equals(pivot.isImportant(), details.important()) ? null : details.important());
        // 회차마다 고른 팀이 다를 수 있으므로 이번에 바꾼 때만 덮어쓴다
        boolean sameShare = pivot.isPrivateToMe() == input.privateToMe() && (input.privateToMe() || input.teamIds() == null
                || Set.copyOf(pivot.getTeamIds()).equals(new HashSet<>(input.teamIds())));
        return new ScheduleInput(day, endDay, start, end, choose(row.getTitle(), pivot.getTitle(), input.title()),
                choose(row.getRemindMinutes(), pivot.getRemindMinutes(), input.remindMinutes()),
                sameShare ? row.isPrivateToMe() : input.privateToMe(), patch, null, allDay,
                sameShare ? row.getTeamIds() : input.teamIds());
    }

    private static Boolean memoSharing(Schedule row, Schedule pivot, String replacement, Boolean requested) {
        if (replacement != null) return !replacement.isEmpty() && Boolean.TRUE.equals(requested);
        if (requested == null || requested == pivot.isMemoShared()) return null;
        if (requested && !row.getId().equals(pivot.getId())) return null;
        return requested;
    }

    private static long spanOf(Schedule row) {
        if (row.getEndDate() != null) return ChronoUnit.DAYS.between(row.getScheduleDate(), row.getEndDate());
        return row.getEndTime() != null && row.getEndTime().isBefore(row.getStartTime()) ? 1 : 0;
    }

    private static <T> T choose(T current, T previous, T requested) {
        return Objects.equals(previous, requested) ? current : requested;
    }

    private static String changed(String previous, String requested) {
        return Objects.toString(previous, "").equals(requested) ? null : requested;
    }
}
