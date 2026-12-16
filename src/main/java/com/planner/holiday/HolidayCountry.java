package com.planner.holiday;

import java.time.LocalDate;
import java.util.Map;

public enum HolidayCountry {

    KR("KR", "대한민국") {
        @Override
        void addHolidays(int year, Map<LocalDate, String> out) {
            KoreanHolidays.add(year, out);
        }
    },
    JP("JP", "日本") {
        @Override
        void addHolidays(int year, Map<LocalDate, String> out) {
            JapaneseHolidays.add(year, out);
        }
    },
    US("US", "United States") {
        @Override
        void addHolidays(int year, Map<LocalDate, String> out) {
            AmericanHolidays.add(year, out);
        }
    };

    private final String code;
    private final String displayName;

    HolidayCountry(String code, String displayName) {
        this.code = code;
        this.displayName = displayName;
    }

    public String code() {
        return code;
    }

    public String displayName() {
        return displayName;
    }

    abstract void addHolidays(int year, Map<LocalDate, String> out);

    public static HolidayCountry fromCode(String value) {
        if (value == null) {
            return null;
        }
        String clean = value.strip();
        for (HolidayCountry country : values()) {
            if (country.code.equalsIgnoreCase(clean)) {
                return country;
            }
        }
        return null;
    }
}
