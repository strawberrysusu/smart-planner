// [자료 기준] U.S. Office of Personnel Management, Federal Holidays
// https://www.opm.gov/policy-data-oversight/pay-leave/federal-holidays/
// 주(州)마다 다른 공휴일과 취임식 날은 넣지 않았어요.

package com.planner.holiday;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;

final class AmericanHolidays {

    private AmericanHolidays() {
    }

    static void add(int year, Map<LocalDate, String> out) {
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 1, 3, DayOfWeek.MONDAY), "Martin Luther King Jr. Day");
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 2, 3, DayOfWeek.MONDAY), "Washington's Birthday");
        HolidayDates.put(out, HolidayDates.lastWeekday(year, 5, DayOfWeek.MONDAY), "Memorial Day");
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 9, 1, DayOfWeek.MONDAY), "Labor Day");
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 10, 2, DayOfWeek.MONDAY), "Columbus Day");
        HolidayDates.put(out, HolidayDates.nthWeekday(year, 11, 4, DayOfWeek.THURSDAY), "Thanksgiving Day");

        addFixed(out, year, 1, 1, "New Year's Day");
        addFixed(out, year, 6, 19, "Juneteenth National Independence Day");
        addFixed(out, year, 7, 4, "Independence Day");
        addFixed(out, year, 11, 11, "Veterans Day");
        addFixed(out, year, 12, 25, "Christmas Day");
    }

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
