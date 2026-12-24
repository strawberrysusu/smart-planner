package com.planner.calendar;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.planner.label.LabelResponse;
import com.planner.spoon.SpoonService;

public final class CalendarResponses {

    private CalendarResponses() {
    }

    public record MonthResponse(String month, List<LabelResponse> labels, List<DayLabelResponse> dayLabels,
            List<ScheduleResponse> schedules, int page, int size, boolean hasMore) {

        public MonthResponse(String month, List<LabelResponse> labels, List<DayLabelResponse> dayLabels,
                List<ScheduleResponse> schedules) {
            this(month, labels, dayLabels, schedules, 0, schedules.size(), false);
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DayLabelResponse(String date, Long labelId, String customName, String customColor,
            String customRevision) {

        public static DayLabelResponse from(DayLabel dayLabel) {
            return new DayLabelResponse(dayLabel.getLabelDate().toString(), dayLabel.getLabelId(),
                    dayLabel.getCustomName(), dayLabel.getCustomColor(), dayLabel.getCustomRevision());
        }
    }

    public record ScheduleResponse(Long id, String date, String endDate, String startTime, String endTime, String title,
            Integer remindMinutes, boolean privateToMe, long revision, String memo, boolean memoShared,
            String address, String meetingUrl, String eventColor, Schedule.OccurrenceLabel occurrenceLabel, boolean recurring,
            boolean completed, int spoonReward, boolean allDay, boolean important, List<Long> teamIds,
            @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean suggestedWalk) {

        public static ScheduleResponse from(Schedule schedule) {
            return from(schedule, false);
        }

        public static ScheduleResponse from(Schedule schedule, boolean recurring) {
            return new ScheduleResponse(schedule.getId(), schedule.getScheduleDate().toString(), endDateOf(schedule),
                    DateTexts.formatTime(schedule.getStartTime()), DateTexts.formatTime(schedule.getEndTime()),
                    schedule.getTitle(), schedule.getRemindMinutes(), schedule.isPrivateToMe(), schedule.getRevision(),
                    schedule.getMemo(), schedule.isMemoShared(), schedule.getAddress(), schedule.getMeetingUrl(),
                    schedule.getEventColor(), schedule.getOccurrenceLabel(), recurring,
                    schedule.isCompleted(), schedule.getSpoonReward(), schedule.isAllDay(), schedule.isImportant(),
                    schedule.getTeamIds(),
                    schedule.isPrivateToMe() && schedule.getRequestId() != null && schedule.getRequestId().startsWith("walk-"));
        }
    }

    public record CompletionRequest(Boolean completed, Long revision) {
    }

    public record CompletionResponse(ScheduleResponse schedule, int grantedSpoons, boolean alreadyRewarded,
            SpoonService.Status spoons) {
    }

    // 팀 달력에는 공유한 일정만 담는다. 메모는 주인이 "팀원에게 공유"를 켠 때만 보낸다.
    public record TeamScheduleResponse(Long id, String date, String endDate, String startTime, String endTime, String title,
            boolean privateToMe, String memo, boolean memoShared, String address, String meetingUrl, String eventColor,
            @JsonInclude(JsonInclude.Include.NON_NULL) Boolean allDay) {

        public static TeamScheduleResponse from(Schedule schedule) {
            return new TeamScheduleResponse(schedule.getId(), schedule.getScheduleDate().toString(), endDateOf(schedule),
                    DateTexts.formatTime(schedule.getStartTime()), DateTexts.formatTime(schedule.getEndTime()),
                    schedule.getTitle(), schedule.isPrivateToMe(),
                    schedule.isMemoShared() ? schedule.getMemo() : null, schedule.isMemoShared(),
                    schedule.getAddress(), schedule.getMeetingUrl(), schedule.getEventColor(), schedule.isAllDay());
        }
    }

    private static String endDateOf(Schedule schedule) {
        return schedule.getEndDate() == null ? null : schedule.getEndDate().toString();
    }

    public record DayLabelRequest(Long labelId, Long previousLabelId, String customName, String customColor,
            String previousCustomRevision) {
    }

    // 고칠 때 privateToMe·revision은 필수다. 빠진 값을 공유로 보면 숨긴 일정이 팀원에게 드러난다. 만들 때 privateToMe가 null이면 팀원에게 공유하며, requestId는 만들 때만 쓴다.
    // teamIds: 보여 줄 팀. 빈 목록이면 나만 보기고, 생략하면 기존 팀을 유지한다.
    // occurrenceLabel: null이면 그대로, labelId가 0이면 떼고 날짜 라벨을 따른다.
    public record ScheduleRequest(String date, String endDate, String startTime, String endTime, String title,
            Integer remindMinutes, Boolean privateToMe, Long revision, String requestId, String memo, Boolean memoShared,
            String address, String meetingUrl, String eventColor, Boolean preventDuplicate,
            Schedule.OccurrenceLabel occurrenceLabel, Boolean allDay, Boolean important, List<Long> teamIds) {
        public Schedule.Details details() {
            return new Schedule.Details(memo, memoShared, address, meetingUrl, eventColor, important);
        }
    }

}
