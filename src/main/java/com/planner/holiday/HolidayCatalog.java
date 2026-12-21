// ====================================================================================
// 이 파일 한눈에 보기: HolidayCatalog.java
// ====================================================================================
// [한마디로] "어느 나라의, 어느 해부터 어느 해까지" 공휴일을 모아서 날짜 순서대로 돌려주는 곳이에요.
// 식당으로 치면 나라별 월력표를 꺼내서 요청한 기간만큼 복사해 주는 담당자예요.
// [사이트에서 언제 실행되나요] GET /api/holidays 요청이 올 때 HolidayController 가 불러요.
// ====================================================================================

package com.planner.holiday;

import java.time.LocalDate;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

// @Service: "이 클래스는 일을 처리하는 주방 담당"이라는 이름표예요. 스프링이 객체를 하나 만들어 두고
// 필요한 곳(HolidayController)에 넣어 줘요.
@Service
public class HolidayCatalog {

    // IP 로 나라를 알아내지 못했거나 지원하지 않는 나라일 때 쓸 기본 나라예요.
    private final HolidayCountry defaultCountry;

    // 생성자예요. 설정 파일의 planner.geo.default-country 값을 읽어 기본 나라를 정해요.
    // 값이 없으면 KR(한국)이에요. 모르는 코드가 적혀 있어도 한국으로 돌아가요.
    public HolidayCatalog(@Value("${planner.geo.default-country:KR}") String defaultCountryCode) {
        HolidayCountry configured = HolidayCountry.fromCode(defaultCountryCode);
        this.defaultCountry = configured == null ? HolidayCountry.KR : configured;
    }

    // IP 조회가 알려 준 나라 코드를 실제 공휴일 표로 바꿔요.
    // 지원하지 않는 나라(예: GB)면 기본 나라를 돌려줘요.
    public HolidayCountry resolve(String countryCode) {
        HolidayCountry found = HolidayCountry.fromCode(countryCode);
        return found == null ? defaultCountry : found;
    }

    // fromYear~toYear(둘 다 포함)의 공휴일을 날짜 순서대로 모아요.
    // 나라별 계산이 해마다 조금씩 다른 날짜를 더하고, 마지막에 요청 범위 밖 날짜는 걸러요.
    // (예: 2027-01-01이 토요일이라 observed 날이 2026-12-31로 잡히는 경우)
    public NavigableMap<LocalDate, String> between(HolidayCountry country, int fromYear, int toYear) {
        Map<LocalDate, String> all = new TreeMap<>();
        // 2027-12-31(2028년 신정 대체)처럼 옆 해 계산에서 나오는 날이 있다.
        // 앞뒤 해도 계산해요. 미국은 1월 1일이 토요일이면 observed 날이 지난해 12월 31일이라서,
        // 2027년만 요청해도 2027-12-31(2028년 신정 대체)을 놓치지 않게 하려면 2028년 계산이 필요해요.
        for (int year = fromYear - 1; year <= toYear + 1; year++) {
            country.addHolidays(year, all);
        }
        NavigableMap<LocalDate, String> result = new TreeMap<>();
        for (Map.Entry<LocalDate, String> entry : all.entrySet()) {
            int year = entry.getKey().getYear();
            if (year >= fromYear && year <= toYear) {
                result.put(entry.getKey(), entry.getValue());
            }
        }
        return result;
    }
}
