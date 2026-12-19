package com.planner.calendar.collab;

import java.time.*;

record MeetingWindow(LocalDateTime start, LocalDateTime end) {
    static MeetingWindow of(LocalDate date, LocalTime start, LocalDate last, LocalTime end) {
        LocalDate finalDate = last == null ? date : last;
        if (last == null && end != null && end.isBefore(start)) finalDate = date.plusDays(1);
        LocalDateTime midnight = finalDate.plusDays(1).atStartOfDay();
        LocalDateTime until;
        if (end == null) {
            // 종료 미정은 달력 화면처럼 1시간으로 보되 그날을 넘기지 않는다.
            LocalDateTime hourLater = finalDate.atTime(start).plusHours(1);
            until = hourLater.isBefore(midnight) ? hourLater : midnight;
        } else {
            until = start.equals(LocalTime.MIDNIGHT) && end.equals(LocalTime.of(23,59)) ? midnight : finalDate.atTime(end);
        }
        return new MeetingWindow(date.atTime(start),until);
    }
    // 부재중으로 표시한 종료 미정 일정은 그날 끝까지 자리를 비운 것으로 본다.
    MeetingWindow untilMidnight() {
        return new MeetingWindow(start, start.toLocalDate().plusDays(1).atStartOfDay());
    }
    boolean overlaps(MeetingWindow b) { return start.isBefore(b.end) && b.start.isBefore(end); }
}
