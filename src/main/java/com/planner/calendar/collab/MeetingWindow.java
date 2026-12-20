package com.planner.calendar.collab;

import java.time.*;

record MeetingWindow(LocalDateTime start, LocalDateTime end) {
    static MeetingWindow of(LocalDate date, LocalTime start, LocalDate last, LocalTime end) {
        LocalDate finalDate = last == null ? date : last;
        if (last == null && end != null && end.isBefore(start)) finalDate = date.plusDays(1);
        LocalDateTime midnight = finalDate.plusDays(1).atStartOfDay();
        LocalDateTime until;
        if (end == null) {
            // 종료 시각이 없으면 달력과 같이 최대 한 시간만 막고 자정에서 끊는다.
            LocalDateTime hourLater = finalDate.atTime(start).plusHours(1);
            until = hourLater.isBefore(midnight) ? hourLater : midnight;
        } else {
            until = start.equals(LocalTime.MIDNIGHT) && end.equals(LocalTime.of(23,59)) ? midnight : finalDate.atTime(end);
        }
        return new MeetingWindow(date.atTime(start),until);
    }
    // 종료 시각이 없는 부재 일정은 한 시간 대신 자정까지 막는다.
    MeetingWindow untilMidnight() {
        return new MeetingWindow(start, start.toLocalDate().plusDays(1).atStartOfDay());
    }
    boolean overlaps(MeetingWindow b) { return start.isBefore(b.end) && b.start.isBefore(end); }
}
