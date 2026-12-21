// 자료: https://www.opm.gov/policy-data-oversight/pay-leave/federal-holidays/ (주별 공휴일·취임식 날 제외)

// ====================================================================================
// 이 파일 한눈에 보기: AmericanHolidays.java
// ====================================================================================
// [한마디로] 미국 연방 공휴일 표예요. 매년 같은 날, "몇 번째 월요일/목요일"인 날을 계산하고
// 토요일·일요일과 겹친 공휴일은 앞뒤 평일(observed)로 한 번 더 표시해요.
// [자료 기준] U.S. Office of Personnel Management, Federal Holidays
// https://www.opm.gov/policy-data-oversight/pay-leave/federal-holidays/
// 주(州)마다 다른 공휴일과 취임식 날은 넣지 않았어요.
// ====================================================================================

package com.planner.holiday;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;

// 미국 연방 공휴일을 계산하는 도구 모음이에요. 객체를 만들지 않고 static 메서드만 써요.
final class AmericanHolidays {

    private AmericanHolidays() {
    }

    // year 해의 공휴일을 out 표에 더해요.
    static void add(int year, Map<LocalDate, String> out) {
        // "몇 번째 월요일/목요일"인 날이에요. 해마다 날짜가 달라져요.
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 1, 3, DayOfWeek.MONDAY), "Martin Luther King Jr. Day");
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 2, 3, DayOfWeek.MONDAY), "Washington's Birthday");
        HolidayDates.put(out, HolidayDates.lastWeekday(year, 5, DayOfWeek.MONDAY), "Memorial Day");
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 9, 1, DayOfWeek.MONDAY), "Labor Day");
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 10, 2, DayOfWeek.MONDAY), "Columbus Day");
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 11, 4, DayOfWeek.THURSDAY), "Thanksgiving Day");

        // 매년 같은 날짜예요. 주말과 겹치면 observed(대체) 날도 함께 넣어요.
        addFixed(out, year, 1, 1, "New Year's Day");
        addFixed(out, year, 6, 19, "Juneteenth National Independence Day");
        addFixed(out, year, 7, 4, "Independence Day");
        addFixed(out, year, 11, 11, "Veterans Day");
        addFixed(out, year, 12, 25, "Christmas Day");
    }

    // 토요일인 1월 1일의 observed 날은 지난해 12월 31일이다.
    // 고정 날짜와, 주말과 겹쳤을 때의 observed 날을 함께 더해요.
    // 토요일이면 전날 금요일, 일요일이면 다음 날 월요일이 쉬는 날이에요.
    // 1월 1일이 토요일이면 observed 날이 지난해 12월 31일이 될 수도 있어요.
    private static void addFixed(Map<LocalDate, String> out, int year, int month, int day, String name) {
        LocalDate date = LocalDate.of(year, month, day);
        HolidayDates.put(out, date, name);
        if (date.getDayOfWeek() == DayOfWeek.SATURDAY) {
            HolidayDates.put(out, date.minusDays(1), name + " (observed)");
        } else if (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
            HolidayDates.put(out, date.plusDays(1), name + " (observed)");
        }
    }
}
