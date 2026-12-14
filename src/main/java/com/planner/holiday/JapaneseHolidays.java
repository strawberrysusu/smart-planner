// ====================================================================================
// 이 파일 한눈에 보기: JapaneseHolidays.java
// ====================================================================================
// [한마디로] 일본 공휴일 표예요. 매년 같은 날, "몇 번째 월요일"인 날, 춘분·추분을 계산하고
// 일요일과 겹친 공휴일의 대체휴일(振替休日)과 공휴일 사이에 낀 국민의 휴일(国民の休日)도 더해요.
// [자료 기준] 내각부 "国民の祝日" https://www8.cao.go.jp/chosei/shukujitsu/gaiyou.html
// 2020년 이후 이름과 날짜를 기준으로 해요. 그 전의 임시 변경(올림픽 등)은 소급하지 않아요.
// ====================================================================================

package com.planner.holiday;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// 일본 공휴일을 계산하는 도구 모음이에요. 객체를 만들지 않고 static 메서드만 써요.
final class JapaneseHolidays {

    private JapaneseHolidays() {
    }

    // year 해의 공휴일을 out 표에 더해요.
    static void add(int year, Map<LocalDate, String> out) {
        // 매년 같은 날짜예요.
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

        // "몇 번째 월요일"인 날이에요. 해마다 날짜가 달라져요.
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 1, 2, DayOfWeek.MONDAY), "成人の日");
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 7, 3, DayOfWeek.MONDAY), "海の日");
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 9, 3, DayOfWeek.MONDAY), "敬老の日");
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 10, 2, DayOfWeek.MONDAY), "スポーツの日");

        // 춘분·추분은 천문 계산으로 정해져요. 1980~2099년에 쓰는 근사식이에요.
        int spring = springEquinoxDay(year);
        int autumn = autumnEquinoxDay(year);
        if (spring > 0) {
            HolidayDates.put(out, LocalDate.of(year, 3, spring), "春分の日");
        }
        if (autumn > 0) {
            HolidayDates.put(out, LocalDate.of(year, 9, autumn), "秋分の日");
        }

        // 공휴일 사이에 낀 평일은 국민의 휴일이에요. 예: 2026-09-22 (경로의 날과 추분의 날 사이)
        addCitizenHolidays(year, out);
        // 일요일과 겹친 공휴일은 다음 평일이 대체휴일이에요. 예: 2026-05-06
        addSubstituteHolidays(out);
        // 대체휴일이 새로 끼어들어 생긴 국민의 휴일이 있으면 한 번 더 채워요.
        addCitizenHolidays(year, out);
    }

    // 1980~2099년 춘분일 근사식이에요. 2100년 이후는 새 공식을 써야 해요.
    // (문법) Math.floor 는 소수점 아래를 버려 정수로 만들어요. int 로 바꾸면 같은 일을 해요.
    static int springEquinoxDay(int year) {
        if (year < 1980 || year > 2099) {
            return -1;
        }
        return (int) Math.floor(20.8431 + 0.242194 * (year - 1980) - (year - 1980) / 4);
    }

    // 1980~2099년 추분일 근사식이에요.
    static int autumnEquinoxDay(int year) {
        if (year < 1980 || year > 2099) {
            return -1;
        }
        return (int) Math.floor(23.2488 + 0.242194 * (year - 1980) - (year - 1980) / 4);
    }

    // 앞뒤 날이 모두 공휴일인 평일을 국민의 휴일로 더해요. 일요일은 이미 쉬는 날이라 넣지 않아요.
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

    // 일요일과 겹친 공휴일마다 다음으로 비어 있는 평일을 대체휴일로 더해요.
    private static void addSubstituteHolidays(Map<LocalDate, String> out) {
        // (문법) List.copyOf 는 표를 훑는 도중에 표에 값을 더해도 안전하도록 지금 목록을 복사해 둬요.
        List<LocalDate> sundayHolidays = new ArrayList<>();
        for (LocalDate date : out.keySet()) {
            if (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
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
