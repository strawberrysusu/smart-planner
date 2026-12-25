package com.planner.calendar.repeat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import org.springframework.http.HttpStatus;
import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.DateTexts;

final class RepeatRule {
    enum Frequency { DAILY, WEEKLY, MONTHLY, YEARLY, CUSTOM }
    static final int MAX_COUNT = 100, MAX_DAYS = 366;
    record Plan(List<LocalDate> dates, String weekdayText, LocalDate until, int interval, Integer monthDay,
                List<LocalDate> customDates) {}

    static Plan plan(LocalDate start, Frequency frequency, String end, List<Integer> weekdays) {
        return plan(start, frequency, end, weekdays, null, null, null, null);
    }

    static Plan plan(LocalDate start, Frequency frequency, String end, List<Integer> weekdays,
                     Integer intervalValue, Integer monthDayValue, List<String> customDates, Integer count) {
        if (frequency == null) throw bad("반복 주기를 선택해 주세요.");
        if (weekdays == null) weekdays = List.of();
        if (weekdays.size() > 7 || weekdays.stream().anyMatch(n -> n == null || n < 1 || n > 7))
            throw bad("요일은 월요일(1)부터 일요일(7)까지 선택해 주세요.");
        var days = new TreeSet<>(weekdays);
        if ((frequency == Frequency.WEEKLY) != !days.isEmpty()) throw bad("매주 반복일 때만 요일을 한 개 이상 선택해 주세요.");
        if (frequency == Frequency.CUSTOM) return customPlan(start, customDates, intervalValue, monthDayValue, count);
        if (customDates != null && !customDates.isEmpty()) throw bad("직접 날짜 선택일 때만 날짜 목록을 입력해 주세요.");
        int interval = intervalValue == null ? 1 : intervalValue;
        if (interval < 1 || interval > MAX_COUNT) throw bad("반복 간격은 1~100 사이로 선택해 주세요.");
        Integer monthDay = null;
        if (frequency == Frequency.MONTHLY) {
            monthDay = monthDayValue == null ? start.getDayOfMonth() : monthDayValue;
            if (monthDay < 1 || monthDay > 31) throw bad("월 반복 날짜는 1~31일 사이로 선택해 주세요.");
        } else if (monthDayValue != null) {
            throw bad("매월 반복할 때만 날짜를 선택해 주세요.");
        }
        boolean byCount = count != null;
        // 윤일이 끼면 다음 해 같은 날짜가 366일 뒤라서, 매년 반복만 그날까지 허용한다.
        long span = frequency == Frequency.YEARLY
                ? Math.max(MAX_DAYS - 1, ChronoUnit.DAYS.between(start, start.plusYears(1))) : MAX_DAYS - 1;
        LocalDate until;
        if (byCount) {
            if (count < 2 || count > MAX_COUNT) throw bad("원본을 포함해 2~100회 사이로 선택해 주세요.");
            until = null;
        } else {
            until = DateTexts.parseDate(end);
            if (until == null || !until.isAfter(start) || ChronoUnit.DAYS.between(start, until) > span) {
                throw bad("반복 종료일은 시작일 다음 날부터 " + span + "일 이내로 선택해 주세요.");
            }
        }
        long limitDays = byCount ? span : ChronoUnit.DAYS.between(start, until);
        LocalDate limit = start.plusDays(limitDays);
        var dates = new ArrayList<LocalDate>();
        dates.add(start);
        LocalDate last = start;
        for (LocalDate d = start.plusDays(1); !d.isAfter(limit); d = d.plusDays(1)) {
            if (!matches(start, d, frequency, interval, days, monthDay)) continue;
            dates.add(d);
            last = d;
            if (dates.size() > MAX_COUNT) throw bad("원본을 포함해 최대 100회까지 생성할 수 있어요. 종료일을 앞당겨 주세요.");
            if (byCount && dates.size() == count) break;
        }
        if (byCount) {
            if (dates.size() < count) throw bad(span + "일 안에 요청한 횟수를 채울 수 없어요. 간격이나 횟수를 조정해 주세요.");
            until = last;
        } else if (dates.size() < 2) {
            throw bad("기간 안에 추가할 회차가 없어요.");
        }
        return new Plan(List.copyOf(dates), String.join(",", days.stream().map(Object::toString).toList()),
                until, interval, monthDay, List.of());
    }

    private static boolean matches(LocalDate start, LocalDate date, Frequency frequency, int interval,
                                   TreeSet<Integer> weekdays, Integer monthDay) {
        return switch (frequency) {
            case DAILY -> ChronoUnit.DAYS.between(start, date) % interval == 0;
            case WEEKLY -> weekdays.contains(date.getDayOfWeek().getValue())
                    && weeksBetween(start, date) % interval == 0;
            case MONTHLY -> date.getDayOfMonth() == monthDay
                    && monthsBetween(start, date) % interval == 0;
            case YEARLY -> date.getMonth() == start.getMonth() && date.getDayOfMonth() == start.getDayOfMonth()
                    && (date.getYear() - start.getYear()) % interval == 0;
            case CUSTOM -> false;
        };
    }

    private static long weeksBetween(LocalDate start, LocalDate date) {
        LocalDate first = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate other = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return ChronoUnit.WEEKS.between(first, other);
    }

    private static int monthsBetween(LocalDate start, LocalDate date) {
        YearMonth first = YearMonth.from(start);
        YearMonth other = YearMonth.from(date);
        return (int) ChronoUnit.MONTHS.between(first, other);
    }

    private static Plan customPlan(LocalDate start, List<String> rawDates, Integer interval, Integer monthDay, Integer count) {
        if (interval != null && interval != 1) throw bad("직접 날짜 선택에는 반복 간격을 사용할 수 없어요.");
        if (monthDay != null) throw bad("매월 반복할 때만 날짜를 선택해 주세요.");
        if (count != null) throw bad("직접 날짜 선택에는 반복 횟수를 사용할 수 없어요.");
        if (rawDates == null || rawDates.isEmpty()) {
            throw bad("직접 선택한 날짜는 시작일 다음 날부터 365일 이내에서 한 개 이상 선택해 주세요.");
        }
        var extra = new TreeSet<LocalDate>();
        for (String text : rawDates) {
            LocalDate date = DateTexts.parseDate(text);
            if (date == null) throw bad("직접 선택한 날짜를 확인해 주세요.");
            if (!date.isAfter(start) || ChronoUnit.DAYS.between(start, date) >= MAX_DAYS) {
                throw bad("직접 선택한 날짜는 시작일 다음 날부터 365일 이내에서 한 개 이상 선택해 주세요.");
            }
            extra.add(date);
        }
        if (extra.size() > MAX_COUNT - 1) throw bad("직접 선택한 날짜는 최대 99개까지 추가할 수 있어요.");
        var dates = new ArrayList<LocalDate>(extra.size() + 1);
        dates.add(start);
        dates.addAll(extra);
        return new Plan(List.copyOf(dates), "", dates.get(dates.size() - 1), 1, null, List.copyOf(extra));
    }

    static CalendarRuleException bad(String msg) { return new CalendarRuleException(HttpStatus.BAD_REQUEST, msg); }
}
