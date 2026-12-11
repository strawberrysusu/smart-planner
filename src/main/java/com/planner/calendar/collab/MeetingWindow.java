package com.planner.calendar.collab;

import java.time.*;

record MeetingWindow(LocalDateTime start, LocalDateTime end) {
    static MeetingWindow of(LocalDate date, LocalTime start, LocalDate last, LocalTime end) {
        LocalDate finalDate = last == null ? date : last;
        if (last == null && end != null && end.isBefore(start)) finalDate = date.plusDays(1);
        // Unknown end: do not promise availability for the rest of that day.
        // The app encodes all-day events as 00:00..23:59 (inclusive last date).
        LocalDateTime until = end == null || (start.equals(LocalTime.MIDNIGHT) && end.equals(LocalTime.of(23,59)))
                ? finalDate.plusDays(1).atStartOfDay() : finalDate.atTime(end);
        return new MeetingWindow(date.atTime(start),until);
    }
    boolean overlaps(MeetingWindow b) { return start.isBefore(b.end) && b.start.isBefore(end); }
}
