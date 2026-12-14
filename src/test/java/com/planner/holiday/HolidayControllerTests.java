// 이 파일 한눈에 보기: HolidayControllerTests.java
// IP 조회가 나라를 알려 줬을 때 컨트롤러가 그 나라 공휴일을 골라 돌려주는지 확인해요.
// 스프링을 켜지 않고 담당자들을 직접 만들어서, 외부 인터넷 없이 빠르게 확인해요.
package com.planner.holiday;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import com.planner.holiday.HolidayResponses.HolidayCalendar;

import tools.jackson.databind.json.JsonMapper;

class HolidayControllerTests {

    // 실제 IP 조회 대신 정해 둔 나라 코드를 돌려주는 담당자를 만들어요.
    private static HolidayController controllerFor(String detectedCountry) {
        GeoIpService geo = new GeoIpService(false, "https://ipwho.is/", "KR",
                Duration.ofSeconds(1), JsonMapper.builder().build()) {
            @Override
            public GeoLocation locate(String remoteAddress) {
                return new GeoLocation(remoteAddress, detectedCountry, true);
            }
        };
        Clock clock = Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"), ZoneId.of("Asia/Seoul"));
        return new HolidayController(geo, new HolidayCatalog("KR"), clock);
    }

    @Test
    void 일본에서_접속하면_일본_공휴일을_돌려준다() {
        HolidayController controller = controllerFor("JP");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.7");

        ResponseEntity<?> response = controller.holidays(request, 2026, 2026);
        HolidayCalendar body = (HolidayCalendar) response.getBody();

        assertThat(body.country()).isEqualTo("JP");
        assertThat(body.countryName()).isEqualTo("日本");
        assertThat(body.detected()).isTrue();
        assertThat(body.holidays())
                .containsEntry("2026-05-06", "振替休日")
                .containsEntry("2026-09-22", "国民の休日");
    }

    @Test
    void 미국에서_접속하면_주말_대체일까지_돌려준다() {
        HolidayController controller = controllerFor("US");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.9");

        ResponseEntity<?> response = controller.holidays(request, 2026, 2026);
        HolidayCalendar body = (HolidayCalendar) response.getBody();

        assertThat(body.country()).isEqualTo("US");
        assertThat(body.detected()).isTrue();
        assertThat(body.holidays())
                .containsEntry("2026-07-03", "Independence Day (observed)")
                .containsEntry("2026-11-26", "Thanksgiving Day");
    }
}
