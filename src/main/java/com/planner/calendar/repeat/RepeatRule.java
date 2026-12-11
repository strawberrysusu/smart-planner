package com.planner.calendar.repeat;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import org.springframework.http.HttpStatus;
import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.DateTexts;

/** Materialized, inclusive, finite recurrence. The source always remains occurrence zero. */
final class RepeatRule {
    enum Frequency { DAILY, WEEKLY, MONTHLY }
    static final int MAX_COUNT = 100, MAX_DAYS = 366;
    record Plan(List<LocalDate> dates, String weekdayText, LocalDate until) {}

    static Plan plan(LocalDate start, Frequency frequency, String end, List<Integer> weekdays) {
        LocalDate until = DateTexts.parseDate(end);
        if (frequency == null || until == null || !until.isAfter(start)
                || ChronoUnit.DAYS.between(start, until) >= MAX_DAYS) {
            throw bad("반복 종료일은 시작일 다음 날부터 시작일 포함 366일 안에서 선택해 주세요.");
        }
        if (weekdays == null) weekdays = List.of();
        if (weekdays.size() > 7 || weekdays.stream().anyMatch(n -> n == null || n < 1 || n > 7))
            throw bad("요일은 월요일(1)부터 일요일(7)까지 선택해 주세요.");
        var days = new TreeSet<>(weekdays);
        if ((frequency == Frequency.WEEKLY) != !days.isEmpty()) throw bad("매주 반복일 때만 요일을 한 개 이상 선택해 주세요.");
        var dates = new ArrayList<LocalDate>();
        dates.add(start);
        for (LocalDate d = start.plusDays(1); !d.isAfter(until); d = d.plusDays(1)) {
            boolean include = switch (frequency) {
                case DAILY -> true;
                case WEEKLY -> days.contains(d.getDayOfWeek().getValue());
                case MONTHLY -> d.getDayOfMonth() == start.getDayOfMonth(); // 31st skips shorter months
            };
            if (include) dates.add(d);
            if (dates.size() > MAX_COUNT) throw bad("원본을 포함해 최대 100회까지 생성할 수 있어요. 종료일을 앞당겨 주세요.");
        }
        if (dates.size() < 2) throw bad("기간 안에 추가할 회차가 없어요.");
        return new Plan(List.copyOf(dates), String.join(",", days.stream().map(Object::toString).toList()), until);
    }
    static CalendarRuleException bad(String msg) { return new CalendarRuleException(HttpStatus.BAD_REQUEST, msg); }
}
