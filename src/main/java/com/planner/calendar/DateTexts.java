package com.planner.calendar;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

// 화면과 주고받는 날짜·시간 글자를 자바 값으로 바꾸고, 다시 글자로 바꾸는 곳.
// 글자 모양: 날짜 "2026-12-09", 달 "2026-12", 시간 "09:30"
// 모양이 틀리면 null 을 돌려준다. 그러면 컨트롤러가 400 으로 답한다
public final class DateTexts {

    // 시간은 00:00 ~ 23:59 만 받는다. STRICT 가 없으면 "24:00" 을 그날 00:00 으로 바꿔서 받아 버린다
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
            // 너무 먼 과거·미래 날짜는 DB에 넣을 수 없으니 막는다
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

    // 이 앱에서 쓰는 해: 1900년 ~ 2999년
    private static boolean isUsableYear(int year) {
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
