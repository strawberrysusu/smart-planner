// ====================================================================================
// 이 파일 한눈에 보기: HolidayResponses.java
// ====================================================================================
// [한마디로] GET /api/holidays 가 돌려주는 영수증 양식이에요.
// 화면은 이 답에서 접속 IP, 적용한 나라, 날짜별 공휴일 이름을 읽어요.
// ====================================================================================

package com.planner.holiday;

import java.util.Map;

// 공휴일 API 의 응답 양식을 모아 둔 서랍이에요. 객체를 만들지 않고 안의 양식만 써요.
public final class HolidayResponses {

    private HolidayResponses() {
    }

    // ip = 서버가 본 접속 주소, country = 실제로 적용한 두 글자 나라 코드,
    // countryName = 그 나라 이름, detected = 외부 IP 조회로 지원하는 나라를 찾았는지,
    // fromYear/toYear = 요청한 기간, holidays = {"2026-01-01":"신정"} 같은 날짜별 이름 표예요.
    public record HolidayCalendar(String ip, String country, String countryName, boolean detected,
            int fromYear, int toYear, Map<String, String> holidays) {
    }
}
