// [자료 기준] 내각부 "国民の祝日" https://www8.cao.go.jp/chosei/shukujitsu/gaiyou.html
// 2020년 이후 이름과 날짜를 기준으로 해요. 그 전의 임시 변경(올림픽 등)은 소급하지 않아요.

package com.planner.holiday;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class JapaneseHolidays {

    private JapaneseHolidays() {
    }

    static void add(int year, Map<LocalDate, String> out) {
        HolidayDates.put(out, LocalDate.of(year, 1, 1), "元日");
        HolidayDates.put(out, LocalDate.of(year, 2, 11), "建国記念の日");
        HolidayDates.put(out, LocalDate.of(year, 2, 23), "天皇誕生日");
        HolidayDates.put(out, LocalDate.of(year, 4, 29), "昭和の日");
        HolidayDates.put(out, LocalDate.of(year, 5, 3), "憲法記念日");
        HolidayDates.put(out, LocalDate.of(year, 5, 4), "みどりの日");
        HolidayDates.put(out, LocalDate.of(year, 5, 5), "こどもの日");
        HolidayDates.put(out, LocalDate.of(year, 8, 11), "山の日");
        HolidayDates.put(out, LocalDate.of(year, 11, 3), "文化の日");
        HolidayDates.put(out, LocalDate.of(year, 11, 23), "勤労感謝の日");

        HolidayDates.put(out, HolidayDates.nthWeekday(year, 1, 2, DayOfWeek.MONDAY), "成人の日");
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 7, 3, DayOfWeek.MONDAY), "海の日");
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 9, 3, DayOfWeek.MONDAY), "敬老の日");
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 10, 2, DayOfWeek.MONDAY), "スポーツの日");

        int spring = springEquinoxDay(year);
        int autumn = autumnEquinoxDay(year);
        if (spring > 0) {
            HolidayDates.put(out, LocalDate.of(year, 3, spring), "春分の日");
        }
        if (autumn > 0) {
            HolidayDates.put(out, LocalDate.of(year, 9, autumn), "秋分の日");
        }

        addCitizenHolidays(year, out);
        addSubstituteHolidays(year, out);
        addCitizenHolidays(year, out);
    }

    // 1980~2099년 춘분일 근사식이에요. 2100년 이후는 새 공식을 써야 해요.
    static int springEquinoxDay(int year) {
        if (year < 1980 || year > 2099) {
            return -1;
        }
        return (int) Math.floor(20.8431 + 0.242194 * (year - 1980) - (year - 1980) / 4);
    }

    static int autumnEquinoxDay(int year) {
        if (year < 1980 || year > 2099) {
            return -1;
        }
        return (int) Math.floor(23.2488 + 0.242194 * (year - 1980) - (year - 1980) / 4);
    }

    private static void addCitizenHolidays(int year, Map<LocalDate, String> out) {
        for (LocalDate date = LocalDate.of(year, 1, 2); date.getYear() == year; date = date.plusDays(1)) {
            if (date.getDayOfWeek() == DayOfWeek.SUNDAY || out.containsKey(date)) {
                continue;
            }
            if (out.containsKey(date.minusDays(1)) && out.containsKey(date.plusDays(1))) {
                HolidayDates.put(out, date, "国民の休日");
            }
        }
    }

    // out에는 옆 해의 공휴일도 들어 있다. 그 해 것만 보지 않으면 이미 넣은 대체휴일 뒤에 하루씩 더 붙는다.
    private static void addSubstituteHolidays(int year, Map<LocalDate, String> out) {
        List<LocalDate> sundayHolidays = new ArrayList<>();
        for (LocalDate date : out.keySet()) {
            if (date.getYear() == year && date.getDayOfWeek() == DayOfWeek.SUNDAY) {
                sundayHolidays.add(date);
            }
        }
        sundayHolidays.sort(null);
        for (LocalDate sunday : sundayHolidays) {
            LocalDate next = sunday.plusDays(1);
            while (out.containsKey(next)) {
                next = next.plusDays(1);
            }
            HolidayDates.put(out, next, "振替休日");
        }
    }
}
