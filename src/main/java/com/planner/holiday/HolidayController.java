package com.planner.holiday;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.MessageResponse;
import com.planner.holiday.HolidayResponses.HolidayCalendar;

import jakarta.servlet.http.HttpServletRequest;

@RestController
public class HolidayController {

    static final int MAX_YEARS = 20;

    private final GeoIpService geoIp;
    private final HolidayCatalog catalog;
    private final Clock clock;

    public HolidayController(GeoIpService geoIp, HolidayCatalog catalog, Clock clock) {
        this.geoIp = geoIp;
        this.catalog = catalog;
        this.clock = clock;
    }

    @GetMapping("/api/holidays")
    public ResponseEntity<?> holidays(HttpServletRequest request,
            @RequestParam(required = false) String country,
            @RequestParam(required = false) Integer fromYear,
            @RequestParam(required = false) Integer toYear) {
        int currentYear = LocalDate.now(clock).getYear();
        int first = fromYear == null ? currentYear : fromYear;
        int last = toYear == null ? first : toYear;
        if (first < 1900 || last > 2100 || last < first || last - first + 1 > MAX_YEARS) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new MessageResponse("공휴일 기간이 올바르지 않습니다. 1900~2100년 사이에서 20년 이하로 요청해 주세요."));
        }

        // 설정에서 고른 나라가 있으면 접속 위치를 확인하지 않는다.
        HolidayCountry chosen = HolidayCountry.fromCode(country);
        GeoIpService.GeoLocation location = chosen != null
                ? new GeoIpService.GeoLocation(request.getRemoteAddr(), chosen.code(), false)
                : geoIp.locate(request.getRemoteAddr());
        HolidayCountry shown = chosen != null ? chosen : catalog.resolve(location.countryCode());

        Map<String, String> holidays = new LinkedHashMap<>();
        catalog.between(shown, first, last).forEach((date, name) -> holidays.put(date.toString(), name));

        boolean detected = location.detected() && HolidayCountry.fromCode(location.countryCode()) != null;
        return ResponseEntity.ok(new HolidayCalendar(location.ip(), shown.code(), shown.displayName(), detected,
                first, last, holidays));
    }
}
