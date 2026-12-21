// ====================================================================================
// 이 파일 한눈에 보기: HolidayDates.java
// ====================================================================================
// [한마디로] 공휴일 표에 날짜와 이름을 넣을 때 쓰는 작은 도우미예요.
// 같은 날짜에 공휴일 이름이 둘 이상이면 지우지 않고 " · "로 이어 붙여요.
// 예를 들어 2025-05-05 한국은 어린이날과 부처님오신날이 겹쳐요.
// ====================================================================================

package com.planner.holiday;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;

// 나라별 공휴일 계산이 함께 쓰는 도구 모음이에요. 객체를 만들지 않고 static 메서드만 써요.
final class HolidayDates {

    private HolidayDates() {
    }

    // 날짜가 이미 표에 있으면 이름을 덧붙여요. " · "는 화면에서 두 이름을 구분하는 가운데 점이에요.
    static void put(Map<LocalDate, String> out, LocalDate date, String name) {
        out.merge(date, name, (before, after) -> before.equals(after) ? before : before + " · " + after);
    }

    // 그 달의 n번째 특정 요일을 찾아요. 예: 1월의 2번째 월요일 = 성인식의 날(일본).
    static LocalDate nthWeekday(int year, int month, int n, DayOfWeek weekday) {
        return LocalDate.of(year, month, 1)
                .with(TemporalAdjusters.dayOfWeekInMonth(n, weekday));
    }

    // 그 달의 마지막 특정 요일을 찾아요. 예: 5월의 마지막 월요일 = 메모리얼 데이(미국).
    static LocalDate lastWeekday(int year, int month, DayOfWeek weekday) {
        return LocalDate.of(year, month, 1)
                .with(TemporalAdjusters.lastInMonth(weekday));
    }
}
