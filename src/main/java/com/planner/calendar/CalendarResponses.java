package com.planner.calendar;

import java.util.List;

import com.planner.label.LabelResponse;

// 캘린더 화면과 주고받는 값의 모양을 모아 둔 곳
public final class CalendarResponses {

    private CalendarResponses() {
    }

    // 한 달 치 내 캘린더: 내 라벨 목록, 날짜별 라벨, 일정
    public record MonthResponse(String month, List<LabelResponse> labels, List<DayLabelResponse> dayLabels,
            List<ScheduleResponse> schedules) {
    }

    // 날짜 하나에 붙은 라벨. date = "2026-12-09"
    public record DayLabelResponse(String date, Long labelId) {

        public static DayLabelResponse from(DayLabel dayLabel) {
            return new DayLabelResponse(dayLabel.getLabelDate().toString(), dayLabel.getLabelId());
        }
    }

    // 일정 하나. startTime, endTime = "09:30" (endTime 은 없을 수 있다).
    // remindMinutes = 시작 몇 분 전에 알릴지 (없으면 null)
    public record ScheduleResponse(Long id, String date, String startTime, String endTime, String title,
            Integer remindMinutes) {

        public static ScheduleResponse from(Schedule schedule) {
            return new ScheduleResponse(schedule.getId(), schedule.getScheduleDate().toString(),
                    DateTexts.formatTime(schedule.getStartTime()), DateTexts.formatTime(schedule.getEndTime()),
                    schedule.getTitle(), schedule.getRemindMinutes());
        }
    }

    // 날짜에 라벨을 붙일 때 화면이 보내는 값
    public record DayLabelRequest(Long labelId) {
    }

    // 일정을 만들거나 고칠 때 화면이 보내는 값. remindMinutes 는 없어도 된다(null = 알림 없음)
    public record ScheduleRequest(String date, String startTime, String endTime, String title,
            Integer remindMinutes) {
    }

}
