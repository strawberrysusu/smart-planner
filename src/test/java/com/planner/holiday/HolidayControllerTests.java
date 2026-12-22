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

        ResponseEntity<?> response = controller.holidays(request, null, 2026, 2026);
        HolidayCalendar body = (HolidayCalendar) response.getBody();

        assertThat(body.country()).isEqualTo("JP");
        assertThat(body.countryName()).isEqualTo("日本");
        assertThat(body.detected()).isTrue();
        assertThat(body.holidays())
                .containsEntry("2026-05-06", "振替休日")
                .containsEntry("2026-09-22", "国民の休日");
    }

    @Test
    void 설정에서_고른_나라가_접속_위치보다_먼저다() {
        HolidayController controller = controllerFor("US");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.9");

        HolidayCalendar japan = (HolidayCalendar) controller.holidays(request, "JP", 2026, 2026).getBody();
        HolidayCalendar unknown = (HolidayCalendar) controller.holidays(request, "ZZ", 2026, 2026).getBody();

        assertThat(japan.country()).isEqualTo("JP");
        assertThat(japan.detected()).isFalse();
        assertThat(japan.holidays()).containsEntry("2026-09-22", "国民の休日");
        assertThat(unknown.country()).isEqualTo("US");
    }

    @Test
    void 미국에서_접속하면_주말_대체일까지_돌려준다() {
        HolidayController controller = controllerFor("US");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.9");

        ResponseEntity<?> response = controller.holidays(request, null, 2026, 2026);
        HolidayCalendar body = (HolidayCalendar) response.getBody();

        assertThat(body.country()).isEqualTo("US");
        assertThat(body.detected()).isTrue();
        assertThat(body.holidays())
                .containsEntry("2026-07-03", "Independence Day (observed)")
                .containsEntry("2026-11-26", "Thanksgiving Day");
    }
}
