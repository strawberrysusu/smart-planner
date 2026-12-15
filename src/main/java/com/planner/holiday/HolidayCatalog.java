package com.planner.holiday;

import java.time.LocalDate;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class HolidayCatalog {

    private final HolidayCountry defaultCountry;

    public HolidayCatalog(@Value("${planner.geo.default-country:KR}") String defaultCountryCode) {
        HolidayCountry configured = HolidayCountry.fromCode(defaultCountryCode);
        this.defaultCountry = configured == null ? HolidayCountry.KR : configured;
    }

    public HolidayCountry resolve(String countryCode) {
        HolidayCountry found = HolidayCountry.fromCode(countryCode);
        return found == null ? defaultCountry : found;
    }

    public NavigableMap<LocalDate, String> between(HolidayCountry country, int fromYear, int toYear) {
        Map<LocalDate, String> all = new TreeMap<>();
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
