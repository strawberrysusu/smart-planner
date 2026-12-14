// ====================================================================================
// 이 파일 한눈에 보기: HolidayController.java
// ====================================================================================
// [한마디로] 화면이 "이 사람 나라 공휴일을 알려 주세요"라고 물으면 답하는 창구예요.
// 접속 IP → 나라 → 그 나라 공휴일 표 순서로 찾아서 한 번에 돌려줘요.
// [사이트에서 언제 실행되나요] 달력 화면이 열리거나 다른 해로 넘어갈 때
// GET /api/holidays?fromYear=2025&toYear=2027 을 불러요.
// [앞뒤로 이어지는 파일]
// frontend/src/holidayStore.ts → 이 파일 → GeoIpService(IP 로 나라 찾기)
//                                        → HolidayCatalog(나라별 공휴일 모으기)
// ====================================================================================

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

// @RestController: 이 클래스가 요청을 받아 JSON 으로 답하는 창구라는 이름표예요.
@RestController
public class HolidayController {

    // 한 번에 만들 수 있는 기간이에요. 화면은 보통 3~5년만 요청해요.
    // 너무 넓은 범위를 허용하면 나라별 계산을 그만큼 많이 해야 해서 서버가 느려질 수 있어요.
    static final int MAX_YEARS = 20;

    private final GeoIpService geoIp;
    private final HolidayCatalog catalog;
    private final Clock clock;

    // 스프링이 IP 조회 담당, 공휴일 담당, 한국 시간 시계를 만들어서 넣어 줘요.
    public HolidayController(GeoIpService geoIp, HolidayCatalog catalog, Clock clock) {
        this.geoIp = geoIp;
        this.catalog = catalog;
        this.clock = clock;
    }

    // fromYear/toYear 를 생략하면 올해 한 해만 돌려줘요. 둘 다 포함하는 기간이에요.
    @GetMapping("/api/holidays")
    public ResponseEntity<?> holidays(HttpServletRequest request,
            @RequestParam(required = false) Integer fromYear,
            @RequestParam(required = false) Integer toYear) {
        // 1단계. 요청한 기간을 확인해요. 잘못된 값은 계산 전에 400 으로 돌려보내요.
        int currentYear = LocalDate.now(clock).getYear();
        int first = fromYear == null ? currentYear : fromYear;
        int last = toYear == null ? first : toYear;
        if (first < 1900 || last > 2100 || last < first || last - first + 1 > MAX_YEARS) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new MessageResponse("공휴일 기간이 올바르지 않습니다. 1900~2100년 사이에서 20년 이하로 요청해 주세요."));
        }

        // 2단계. 서버가 본 접속 IP 로 나라를 찾아요. 사설 IP이거나 외부 조회가 실패하면 기본 나라(한국)예요.
        // 운영 서버는 nginx 뒤에 있어서 forwarded 설정이 X-Forwarded-For 를 반영한 값을 getRemoteAddr 로 줘요.
        GeoIpService.GeoLocation location = geoIp.locate(request.getRemoteAddr());
        HolidayCountry country = catalog.resolve(location.countryCode());

        // 3단계. 날짜별 이름을 "2026-01-01" 같은 글자 키로 바꿔요. JSON 의 키는 글자여야 하기 때문이에요.
        Map<String, String> holidays = new LinkedHashMap<>();
        catalog.between(country, first, last).forEach((date, name) -> holidays.put(date.toString(), name));

        // detected 는 "외부 조회가 성공했고, 그 나라를 지원해서 실제로 적용했는지"를 뜻해요.
        // 예를 들어 영국(GB)에서 접속하면 조회는 성공하지만 지원하지 않아 한국 표를 쓰고 detected 는 false 예요.
        boolean detected = location.detected() && HolidayCountry.fromCode(location.countryCode()) != null;
        return ResponseEntity.ok(new HolidayCalendar(location.ip(), country.code(), country.displayName(), detected,
                first, last, holidays));
    }
}
