package com.planner.calendar;

import java.util.List;

import com.planner.label.LabelResponse;

// 캘린더 화면과 주고받는 값의 모양을 모아 둔 곳
public final class CalendarResponses {

    private CalendarResponses() {
    }

    // 한 달 치 내 캘린더: 내 라벨 목록, 날짜별 라벨, 일정.
    // 그 달과 겹치는 일정은 한 번만 담고 원래 시작일·종료일을 보낸다.
    public record MonthResponse(String month, List<LabelResponse> labels, List<DayLabelResponse> dayLabels,
            List<ScheduleResponse> schedules) {
    }

    // 날짜 하나에 붙은 라벨. date = "2026-12-09"
    public record DayLabelResponse(String date, Long labelId) {

        public static DayLabelResponse from(DayLabel dayLabel) {
            return new DayLabelResponse(dayLabel.getLabelDate().toString(), dayLabel.getLabelId());
        }
    }

    // 내 일정 하나. startTime, endTime = "09:30" (endTime 은 없을 수 있다).
    // remindMinutes = 시작 몇 분 전에 알릴지 (없으면 null), privateToMe = "나만 보기" 일정인지,
    // revision = 판 번호 (화면이 고치기·지우기 때 그대로 돌려보낸다)
    // endDate가 null이면 예전 단일/야간 일정, 아니면 입력한 종료 날짜다.
    public record ScheduleResponse(Long id, String date, String endDate, String startTime, String endTime, String title,
            Integer remindMinutes, boolean privateToMe, long revision, String memo, boolean memoShared,
            String address, String meetingUrl, String eventColor) {

        public static ScheduleResponse from(Schedule schedule) {
            return new ScheduleResponse(schedule.getId(), schedule.getScheduleDate().toString(), endDateOf(schedule),
                    DateTexts.formatTime(schedule.getStartTime()), DateTexts.formatTime(schedule.getEndTime()),
                    schedule.getTitle(), schedule.getRemindMinutes(), schedule.isPrivateToMe(), schedule.getRevision(),
                    schedule.getMemo(), schedule.isMemoShared(), schedule.getAddress(), schedule.getMeetingUrl(), schedule.getEventColor());
        }
    }

    // 팀 캘린더에 보이는 일정 하나. 알림 설정은 팀원에게 보내지 않는다.
    // 남의 "나만 보기" 일정은 제목 대신 "비공개 일정"이 들어가고 일정 번호(id)도 보내지 않는다(null). 시간은 보인다.
    // 번호가 그대로면, 공유일 때 본 일정이 나중에 "나만 보기"로 바뀌어도 같은 번호로 어디로 옮겼는지 알아볼 수 있었다 (독립 리뷰 D12)
    public record TeamScheduleResponse(Long id, String date, String endDate, String startTime, String endTime, String title,
            boolean privateToMe, String memo, boolean memoShared, String address, String meetingUrl, String eventColor) {

        public static final String HIDDEN_TITLE = "비공개 일정";

        // viewerId = 팀 캘린더를 보는 사람. 자기 일정은 "나만 보기"여도 제목과 번호가 그대로 보인다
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

    // 날짜에 라벨을 붙일 때 화면이 보내는 값. previousLabelId = 화면이 그 날짜에 보던 라벨 번호 (없었으면 0). 꼭 있어야 한다
    public record DayLabelRequest(Long labelId, Long previousLabelId) {
    }

    // 일정을 만들거나 고칠 때 화면이 보내는 값. remindMinutes 는 없어도 된다(null = 알림 없음).
    // 만들 때는 privateToMe 가 없어도 된다(null = 팀원에게 공유). revision 은 쓰지 않는다.
    // requestId 는 만들 때만 쓴다: "일정 추가" 한 번마다 화면이 만든 요청 번호 (없어도 된다, 아래 CalendarController 참고).
    // 고칠 때는 privateToMe 와 revision(화면이 받은 판 번호)이 꼭 있어야 한다. 빠지면 400 이다
    // ("나만 보기"가 빠진 고치기를 공유로 보면, 숨겨 둔 일정이 모르는 사이에 팀원에게 보이게 되기 때문이다)
    public record ScheduleRequest(String date, String endDate, String startTime, String endTime, String title,
            Integer remindMinutes, Boolean privateToMe, Long revision, String requestId, String memo, Boolean memoShared,
            String address, String meetingUrl, String eventColor) {
        public Schedule.Details details() {
            return new Schedule.Details(memo, memoShared, address, meetingUrl, eventColor);
        }
    }

}
