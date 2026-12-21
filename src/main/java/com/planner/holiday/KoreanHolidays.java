// 2026-12-11 검토. 2024~2027년의 발표된 음력·대체·선거·임시공휴일을 담았다.

// ====================================================================================
// 이 파일 한눈에 보기: KoreanHolidays.java
// ====================================================================================
// [한마디로] 한국 공휴일 표예요. 화면(frontend/src/krHolidayData.ts)에 있던 표를 서버로 옮겨 왔어요.
// 매년 같은 양력 날짜와, 2024~2027년에만 있는 음력 명절·대체공휴일·선거일을 합쳐요.
// [자료 기준] 2026-12-11 검토. 2024~2027년의 발표된 음력·대체·선거·임시공휴일을 담았어요.
// 2024 과기정통부 https://www.kasi.re.kr/publication/post/newsMaterial/29633
// 2025 우주항공청 https://www.kasi.re.kr/kor/publication/post/newsMaterial/30071
// 2026 우주항공청 https://www.kasa.go.kr/prog/plcyBrf/brief/kor/sub01_01_04/view.do?plcyBrfNo=202
// 2027 우주항공청 https://www.kasa.go.kr/prog/plcyBrf/brief/kor/sub01_01_04/view.do?mno=sub01_01_04&plcyBrfNo=431
// 2026년 5월 법령 개정(노동절·제헌절) https://www.law.go.kr/LSW/lsInfoR.do?ancYnChk=0&efYd=20260511&lsiSeq=285779
// ====================================================================================

package com.planner.holiday;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

// 한국 공휴일을 계산하는 도구 모음이에요. 객체를 만들지 않고 static 메서드만 써요.
final class KoreanHolidays {

    private KoreanHolidays() {
    }

    // 해마다 같은 양력 날짜예요. 2013년부터 이 고정일을 적용해요.
    // (그 전에는 한글날 재지정 등 연혁이 달라서 소급하지 않아요.)
    private static final Map<String, String> FIXED = Map.of(
            "01-01", "신정",
            "03-01", "3·1절",
            "05-05", "어린이날",
            "06-06", "현충일",
            "08-15", "광복절",
            "10-03", "개천절",
            "10-09", "한글날",
            "12-25", "성탄절");

    // 연도까지 정확히 맞아야 하는 날들이에요. 음력 명절, 대체공휴일, 선거일, 임시공휴일이에요.
    // (문법) 세 개의 큰따옴표(""")는 여러 줄 글자를 그대로 적는 text block 이에요.
    // 한 줄이 "날짜 이름" 모양이고, 아래 table 메서드가 첫 빈칸을 기준으로 둘로 나눠요.
    private static final Map<String, String> BY_DATE = table("""
            2024-02-09 설날 연휴
            2024-02-10 설날
            2024-02-11 설날 연휴
            2024-02-12 대체공휴일(설날)
            2024-04-10 제22대 국회의원선거일
            2024-05-06 대체공휴일(어린이날)
            2024-05-15 부처님오신날
            2024-09-16 추석 연휴
            2024-09-17 추석
            2024-09-18 추석 연휴
            2024-10-01 국군의 날(임시공휴일)
            2025-01-27 임시공휴일
            2025-01-28 설날 연휴
            2025-01-29 설날
            2025-01-30 설날 연휴
            2025-03-03 대체공휴일(3·1절)
            2025-05-05 부처님오신날
            2025-05-06 대체공휴일(부처님오신날)
            2025-06-03 제21대 대통령선거일(임시공휴일)
            2025-10-05 추석 연휴
            2025-10-06 추석
            2025-10-07 추석 연휴
            2025-10-08 대체공휴일(추석)
            2026-02-16 설날 연휴
            2026-02-17 설날
            2026-02-18 설날 연휴
            2026-03-02 대체공휴일(3·1절)
            2026-05-24 부처님오신날
            2026-05-25 대체공휴일(부처님오신날)
            2026-06-03 제9회 전국동시지방선거일
            2026-08-17 대체공휴일(광복절)
            2026-09-24 추석 연휴
            2026-09-25 추석
            2026-09-26 추석 연휴
            2026-10-05 대체공휴일(개천절)
            2027-02-06 설날 연휴
            2027-02-07 설날
            2027-02-08 설날 연휴
            2027-02-09 대체공휴일(설날)
            2027-05-03 대체공휴일(노동절)
            2027-05-13 부처님오신날
            2027-07-19 대체공휴일(제헌절)
            2027-08-16 대체공휴일(광복절)
            2027-09-14 추석 연휴
            2027-09-15 추석
            2027-09-16 추석 연휴
            2027-10-04 대체공휴일(개천절)
            2027-10-11 대체공휴일(한글날)
            2027-12-27 대체공휴일(성탄절)
            """);

    // year 해의 공휴일을 out 표에 더해요. 표에 없는 해는 양력 고정일만 들어가요.
    static void add(int year, Map<LocalDate, String> out) {
        // 2012년 이전은 고정일도 소급하지 않는다.
        // 2012년 이전은 고정일도 소급하지 않아요. (README 의 "한국 달력의 빨간 날짜" 참고)
        if (year < 2013) {
            return;
        }
        for (Map.Entry<String, String> entry : FIXED.entrySet()) {
            HolidayDates.put(out, LocalDate.of(year, month(entry.getKey()), day(entry.getKey())), entry.getValue());
        }
        // 노동절·제헌절은 2026년 5월 법령 개정부터라 그 전 해에는 넣지 않는다.
        // 2026년 5월 법령 개정으로 노동절과 제헌절이 공휴일이 됐어요. 그 전 해에는 넣지 않아요.
        if (year >= 2026) {
            HolidayDates.put(out, LocalDate.of(year, 5, 1), "노동절");
            HolidayDates.put(out, LocalDate.of(year, 7, 17), "제헌절");
        }
        // 그 해에만 있는 날들을 더해요. 같은 날짜에 고정일 이름이 있으면 " · "로 이어 붙여요.
        String prefix = year + "-";
        for (Map.Entry<String, String> entry : BY_DATE.entrySet()) {
            if (entry.getKey().startsWith(prefix)) {
                HolidayDates.put(out, LocalDate.parse(entry.getKey()), entry.getValue());
            }
        }
    }

    // "05-05"에서 앞 두 글자를 숫자로 바꿔요.
    private static int month(String monthDay) {
        return Integer.parseInt(monthDay.substring(0, 2));
    }

    // "05-05"에서 뒤 두 글자를 숫자로 바꿔요.
    private static int day(String monthDay) {
        return Integer.parseInt(monthDay.substring(3, 5));
    }

    // 여러 줄 표를 "날짜 → 이름" 표로 바꿔요. 빈 줄은 건너뛰어요.
    private static Map<String, String> table(String text) {
        Map<String, String> map = new LinkedHashMap<>();
        for (String line : text.split("\n")) {
            String clean = line.strip();
            if (clean.isEmpty()) {
                continue;
            }
            int space = clean.indexOf(' ');
            map.put(clean.substring(0, space), clean.substring(space + 1).strip());
        }
        return Map.copyOf(map);
    }
}
