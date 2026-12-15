package com.planner.holiday;

import java.util.Map;

public final class HolidayResponses {

    private HolidayResponses() {
    }

    public record HolidayCalendar(String ip, String country, String countryName, boolean detected,
            int fromYear, int toYear, Map<String, String> holidays) {
    }
}
