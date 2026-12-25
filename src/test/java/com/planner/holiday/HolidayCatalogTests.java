package com.planner.holiday;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.Test;

class HolidayCatalogTests {

    private final HolidayCatalog catalog = new HolidayCatalog("KR");

    @Test
    void 한국의_음력명절과_대체공휴일과_새로_지정된_노동절을_찾는다() {
        Map<LocalDate, String> holidays = catalog.between(HolidayCountry.KR, 2026, 2026);

        assertThat(holidays)
                .containsEntry(LocalDate.of(2026, 1, 1), "신정")
                .containsEntry(LocalDate.of(2026, 2, 17), "설날")
                .containsEntry(LocalDate.of(2026, 3, 2), "대체공휴일(3·1절)")
                .containsEntry(LocalDate.of(2026, 5, 1), "노동절")
                .containsEntry(LocalDate.of(2026, 5, 5), "어린이날")
                .containsEntry(LocalDate.of(2026, 5, 24), "부처님오신날")
                .containsEntry(LocalDate.of(2026, 5, 25), "대체공휴일(부처님오신날)")
                .containsEntry(LocalDate.of(2026, 7, 17), "제헌절")
                .containsEntry(LocalDate.of(2026, 9, 25), "추석")
                .containsEntry(LocalDate.of(2026, 10, 5), "대체공휴일(개천절)")
                .containsEntry(LocalDate.of(2026, 12, 25), "성탄절");
    }

    @Test
    void 같은_날에_공휴일이_겹치면_이름을_이어_붙인다() {
        Map<LocalDate, String> holidays = catalog.between(HolidayCountry.KR, 2025, 2025);

        assertThat(holidays).containsEntry(LocalDate.of(2025, 5, 5), "어린이날 · 부처님오신날");
    }

    @Test
    void 한국은_표에_없는_해에도_양력_고정일은_찾는다() {
        Map<LocalDate, String> holidays = catalog.between(HolidayCountry.KR, 2028, 2028);

        assertThat(holidays)
                .containsEntry(LocalDate.of(2028, 1, 1), "신정")
                .containsEntry(LocalDate.of(2028, 5, 5), "어린이날")
                .doesNotContainKey(LocalDate.of(2028, 2, 2));
    }

    @Test
    void 일본의_두번째_월요일과_춘분추분_대체휴일_국민의휴일을_찾는다() {
        Map<LocalDate, String> holidays = catalog.between(HolidayCountry.JP, 2026, 2026);

        assertThat(holidays)
                .containsEntry(LocalDate.of(2026, 1, 1), "元日")
                .containsEntry(LocalDate.of(2026, 1, 12), "成人の日")
                .containsEntry(LocalDate.of(2026, 3, 20), "春分の日")
                .containsEntry(LocalDate.of(2026, 5, 5), "こどもの日")
                .containsEntry(LocalDate.of(2026, 5, 6), "振替休日")
                .containsEntry(LocalDate.of(2026, 7, 20), "海の日")
                .containsEntry(LocalDate.of(2026, 9, 21), "敬老の日")
                .containsEntry(LocalDate.of(2026, 9, 22), "国民の休日")
                .containsEntry(LocalDate.of(2026, 9, 23), "秋分の日")
                .containsEntry(LocalDate.of(2026, 10, 12), "スポーツの日")
                .containsEntry(LocalDate.of(2026, 11, 23), "勤労感謝の日");
    }

    @Test
    void 일본은_일요일과_겹친_공휴일을_다음_평일로_옮긴다() {
        Map<LocalDate, String> holidays = catalog.between(HolidayCountry.JP, 2027, 2027);

        assertThat(holidays)
                .containsEntry(LocalDate.of(2027, 3, 21), "春分の日")
                .containsEntry(LocalDate.of(2027, 3, 22), "振替休日");
    }

    @Test
    void 일본의_대체휴일은_여러_해를_함께_계산해도_하루만_생긴다() {
        Map<LocalDate, String> holidays = catalog.between(HolidayCountry.JP, 2025, 2027);

        assertThat(holidays.entrySet().stream().filter(day -> day.getValue().equals("振替休日")).map(Map.Entry::getKey))
                .containsExactly(LocalDate.of(2025, 2, 24), LocalDate.of(2025, 5, 6), LocalDate.of(2025, 11, 24),
                        LocalDate.of(2026, 5, 6), LocalDate.of(2027, 3, 22));
    }

    @Test
    void 미국의_연방공휴일과_주말_대체일을_찾는다() {
        Map<LocalDate, String> holidays = catalog.between(HolidayCountry.US, 2026, 2026);

        assertThat(holidays)
                .containsEntry(LocalDate.of(2026, 1, 1), "New Year's Day")
                .containsEntry(LocalDate.of(2026, 1, 19), "Martin Luther King Jr. Day")
                .containsEntry(LocalDate.of(2026, 2, 16), "Washington's Birthday")
                .containsEntry(LocalDate.of(2026, 5, 25), "Memorial Day")
                .containsEntry(LocalDate.of(2026, 6, 19), "Juneteenth National Independence Day")
                .containsEntry(LocalDate.of(2026, 7, 3), "Independence Day (observed)")
                .containsEntry(LocalDate.of(2026, 7, 4), "Independence Day")
                .containsEntry(LocalDate.of(2026, 11, 26), "Thanksgiving Day")
                .containsEntry(LocalDate.of(2026, 12, 25), "Christmas Day");
    }

    @Test
    void 미국은_해가_바뀌는_신정_대체일도_앞뒤_해에_맞춰_넣는다() {
        Map<LocalDate, String> holidays = catalog.between(HolidayCountry.US, 2027, 2027);

        assertThat(holidays)
                .containsEntry(LocalDate.of(2027, 6, 18), "Juneteenth National Independence Day (observed)")
                .containsEntry(LocalDate.of(2027, 7, 5), "Independence Day (observed)")
                .containsEntry(LocalDate.of(2027, 12, 24), "Christmas Day (observed)")
                .containsEntry(LocalDate.of(2027, 12, 31), "New Year's Day (observed)");
    }

    @Test
    void 지원하지_않는_나라_코드는_기본_나라인_한국으로_바꾼다() {
        assertThat(catalog.resolve("GB")).isEqualTo(HolidayCountry.KR);
        assertThat(catalog.resolve("jp")).isEqualTo(HolidayCountry.JP);
        assertThat(catalog.resolve(null)).isEqualTo(HolidayCountry.KR);
    }
}
