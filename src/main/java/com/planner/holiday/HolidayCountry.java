// ====================================================================================
// 이 파일 한눈에 보기: HolidayCountry.java
// ====================================================================================
// [한마디로] 달력에 빨간 날로 표시할 공휴일을 어느 나라 기준으로 찾을지 정하는 이름표예요.
// 지금은 한국(KR), 일본(JP), 미국(US) 세 나라를 지원해요.
// [사이트에서 언제 실행되나요] 화면이 /api/holidays 를 부를 때, 접속한 IP 의 나라를 이 이름표로
// 바꿔서 그 나라 공휴일 표를 골라요.
// ====================================================================================

package com.planner.holiday;

import java.time.LocalDate;
import java.util.Map;

// 지원하는 나라 목록이에요. 각 나라마다 "그 해의 공휴일을 표에 더하는 일"을 스스로 해요.
// (문법) enum 은 정해진 이름 여러 개를 한 묶음으로 만드는 자바 도구예요. switch 대신 나라별 계산을
// 각 항목에 붙여 둘 수 있어서, 새 나라를 더할 때 이 파일과 새 계산 파일만 건드리면 돼요.
public enum HolidayCountry {

    // 한국: 음력 명절·대체공휴일·선거일은 2024~2027년 표에만 있고, 그 밖의 해는 양력 고정일만 켜요.
    KR("KR", "대한민국") {
        @Override
        void addHolidays(int year, Map<LocalDate, String> out) {
            KoreanHolidays.add(year, out);
        }
    },
    // 일본: 성인식·바다의 날처럼 "몇 번째 월요일"인 날과 춘분·추분, 대체휴일·국민의 휴일을 계산해요.
    JP("JP", "日本") {
        @Override
        void addHolidays(int year, Map<LocalDate, String> out) {
            JapaneseHolidays.add(year, out);
        }
    },
    // 미국: 연방 공휴일과, 주말에 겹칠 때 앞뒤 평일로 옮기는 observed(대체) 날을 함께 넣어요.
    US("US", "United States") {
        @Override
        void addHolidays(int year, Map<LocalDate, String> out) {
            AmericanHolidays.add(year, out);
        }
    };

    // IP 조회 결과가 돌려주는 두 글자 나라 코드예요. 예: "KR", "JP", "US".
    private final String code;
    // 화면에 보여 줄 나라 이름이에요.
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

    // 그 해의 공휴일을 out 표에 더해요. 같은 날짜에 이름이 둘이면 " · "로 이어 붙여요.
    abstract void addHolidays(int year, Map<LocalDate, String> out);

    // 두 글자 코드를 나라 이름표로 바꿔요. 모르는 코드(예: "GB")면 null 을 돌려줘요.
    // null 은 "지원하지 않는 나라"라는 뜻이고, 부르는 쪽이 기본 나라(한국)로 바꿔요.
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
