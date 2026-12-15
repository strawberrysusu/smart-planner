package com.planner.calendar;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

public final class DateTexts {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm")
            .withResolverStyle(ResolverStyle.STRICT);

    private DateTexts() {
    }

    public static LocalDate parseDate(String text) {
        if (text == null) {
            return null;
        }
        try {
            LocalDate date = LocalDate.parse(text);
            return isUsableYear(date.getYear()) ? date : null;
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    public static YearMonth parseMonth(String text) {
        if (text == null) {
            return null;
        }
        try {
            YearMonth month = YearMonth.parse(text);
            return isUsableYear(month.getYear()) ? month : null;
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    static boolean isUsableYear(int year) {
        return year >= 1900 && year <= 2999;
    }

    public static LocalTime parseTime(String text) {
        if (text == null) {
            return null;
        }
        try {
            return LocalTime.parse(text, TIME);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    public static String formatTime(LocalTime time) {
        return time == null ? null : time.format(TIME);
    }

}
