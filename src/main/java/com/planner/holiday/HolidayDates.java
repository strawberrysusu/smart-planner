package com.planner.holiday;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;

final class HolidayDates {

    private HolidayDates() {
    }

    static void put(Map<LocalDate, String> out, LocalDate date, String name) {
        out.merge(date, name, (before, after) -> before.equals(after) ? before : before + " · " + after);
    }

    static LocalDate nthWeekday(int year, int month, int n, DayOfWeek weekday) {
        return LocalDate.of(year, month, 1)
                .with(TemporalAdjusters.dayOfWeekInMonth(n, weekday));
    }

    static LocalDate lastWeekday(int year, int month, DayOfWeek weekday) {
        return LocalDate.of(year, month, 1)
                .with(TemporalAdjusters.lastInMonth(weekday));
    }
}
