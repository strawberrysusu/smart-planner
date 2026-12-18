package com.planner.calendar;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.planner.label.LabelResponse;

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
            String address, String meetingUrl, String eventColor, Schedule.OccurrenceLabel occurrenceLabel, boolean recurring) {

        public static ScheduleResponse from(Schedule schedule) {
            return from(schedule, false);
        }

        public static ScheduleResponse from(Schedule schedule, boolean recurring) {
            return new ScheduleResponse(schedule.getId(), schedule.getScheduleDate().toString(), endDateOf(schedule),
                    DateTexts.formatTime(schedule.getStartTime()), DateTexts.formatTime(schedule.getEndTime()),
                    schedule.getTitle(), schedule.getRemindMinutes(), schedule.isPrivateToMe(), schedule.getRevision(),
                    schedule.getMemo(), schedule.isMemoShared(), schedule.getAddress(), schedule.getMeetingUrl(),
                    schedule.getEventColor(), schedule.getOccurrenceLabel(), recurring);
        }
    }

    // 남의 "나만 보기" 일정은 제목 대신 "비공개 일정"이 들어가고 일정 번호(id)도 보내지 않는다(null). 시간은 보인다.
    // 번호가 그대로면, 공유일 때 본 일정이 나중에 "나만 보기"로 바뀌어도 같은 번호로 어디로 옮겼는지 알아볼 수 있었다 (독립 리뷰 D12)
    // 이 양식에도 종료 날짜(endDate)와 덧붙이는 칸(메모·주소·회의 주소·색)이 있어요.
    // 남의 "나만 보기" 일정이면 그 칸들도 비워서(null) 보내요. 메모는 주인이 "팀원에게 공유"를 켠
    // 때만 팀원에게 가고, 주인이 자기 일정을 볼 때는 공유 여부와 상관없이 보여요.
    public record TeamScheduleResponse(Long id, String date, String endDate, String startTime, String endTime, String title,
            boolean privateToMe, String memo, boolean memoShared, String address, String meetingUrl, String eventColor) {

        public static final String HIDDEN_TITLE = "비공개 일정";

        public static TeamScheduleResponse from(Schedule schedule, Long viewerId) {
            boolean owner = schedule.getUserId().equals(viewerId);
            boolean hidden = schedule.isPrivateToMe() && !owner;
            return new TeamScheduleResponse(hidden ? null : schedule.getId(), schedule.getScheduleDate().toString(), endDateOf(schedule),
                    DateTexts.formatTime(schedule.getStartTime()), DateTexts.formatTime(schedule.getEndTime()),
                    hidden ? HIDDEN_TITLE : schedule.getTitle(), schedule.isPrivateToMe(),
                    !hidden && (owner || schedule.isMemoShared()) ? schedule.getMemo() : null,
                    !hidden && schedule.isMemoShared(), hidden ? null : schedule.getAddress(),
                    hidden ? null : schedule.getMeetingUrl(), hidden ? null : schedule.getEventColor());
        }
    }

    private static String endDateOf(Schedule schedule) {
        return schedule.getEndDate() == null ? null : schedule.getEndDate().toString();
    }

    public record DayLabelRequest(Long labelId, Long previousLabelId, String customName, String customColor,
            String previousCustomRevision) {
    }

    // 만들 때는 privateToMe 가 없어도 된다(null = 팀원에게 공유). revision 은 쓰지 않는다.
    // requestId 는 만들 때만 쓴다: "일정 추가" 한 번마다 화면이 만든 요청 번호 (없어도 된다, 아래 CalendarController 참고).
    // 고칠 때는 privateToMe 와 revision(화면이 받은 판 번호)이 꼭 있어야 한다. 빠지면 400 이다
    // ("나만 보기"가 빠진 고치기를 공유로 보면, 숨겨 둔 일정이 모르는 사이에 팀원에게 보이게 되기 때문이다)
    // occurrenceLabel = 이 일정에만 붙일 라벨. 빠지면(null) 그대로 두고, 번호가 0이면 떼서 날짜 라벨을 따라가게 한다.
    public record ScheduleRequest(String date, String endDate, String startTime, String endTime, String title,
            Integer remindMinutes, Boolean privateToMe, Long revision, String requestId, String memo, Boolean memoShared,
            String address, String meetingUrl, String eventColor, Boolean preventDuplicate,
            Schedule.OccurrenceLabel occurrenceLabel) {
        public Schedule.Details details() {
            return new Schedule.Details(memo, memoShared, address, meetingUrl, eventColor);
        }
    }

}
