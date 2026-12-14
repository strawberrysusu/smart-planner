// ====================================================================================
// 이 파일 한눈에 보기: DateTexts.java
// ====================================================================================
// [한마디로]
// 화면이 보낸 날짜·시간 글자("2026-12-09", "09:30")를 자바가 계산할 수 있는 값으로 바꾸고,
// 반대로 시간 값을 다시 글자로 바꿔 주는 작은 도구 모음이에요.
// 식당으로 치면 손님이 주문서에 손글씨로 적은 날짜를 주방이 쓰는 표준 양식으로 옮겨 적는 일이에요.
//
// [왜 필요한가요]
// 글자는 "2026-13-45" 처럼 엉터리일 수도 있어요. 이 파일이 없으면 날짜를 바꾸는 코드가
// 컨트롤러마다 따로 흩어지고, 어디선가 엉터리 날짜가 DB 에 들어갈 수 있어요.
//
// [사이트에서 언제 실행되나요]
// 달력을 불러오거나, 날짜에 라벨을 붙이거나, 일정을 저장할 때 CalendarController 가 이 도구를 써요.
// 그 밖에 목표(GoalController), 팀 캘린더(TeamController), 일정 검색(CalendarSearchController),
// 반복 일정(repeat 폴더), 일정 파일 가져오기·내보내기(ical 폴더)도 같은 도구를 써요.
//
// [앞뒤로 이어지는 파일]
// 위의 컨트롤러와 서비스들, CalendarResponses → 이 파일
// 이 파일은 다른 우리 파일을 부르지 않고 자바 기본 도구만 써요.
//
// [이 파일에 나오는 낯선 말]
// - 컨트롤러(Controller): 주문 받는 직원이에요. 손님(브라우저)의 요청을 받아 주방에 넘겨요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
// - static: 객체를 만들지 않고도 쓸 수 있다는 표시예요. final: 한 번 정하면 바꿀 수 없다는 표시예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar 폴더(패키지)에 있어요. 달력과 일정에 관한 코드를 모아 둔 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요. 모두 자바 기본 도구예요.
// - LocalDate / LocalTime / YearMonth: 날짜("2026-12-09") / 시각("09:30") / 달("2026-12") 을 담는 상자
// - DateTimeFormatter: 시각을 어떤 글자 모양으로 읽고 쓸지 정해 두는 틀
// - DateTimeParseException: 글자가 그 모양이 아니라서 읽지 못했다는 신호(예외)
// - ResolverStyle: 틀을 얼마나 엄격하게 지킬지 고르는 목록
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

// 화면과 주고받는 날짜·시간 글자를 자바 값으로 바꾸고, 다시 글자로 바꾸는 곳.
// 글자 모양: 날짜 "2026-12-09", 달 "2026-12", 시간 "09:30"
// 모양이 틀리면 null 을 돌려준다. 그러면 컨트롤러가 400 으로 답한다
// (400 은 보낸 내용이 잘못됐다는 응답 번호예요)
//
// (문법) public final class 의 final 은 "이 클래스를 물려받아 확장할 수 없다"는 뜻이에요.
// 이 클래스는 도구 모음이라 객체를 만들 일이 없고, 아래 생성자도 private 로 막아 두었어요.
public final class DateTexts {

    // 시간 글자의 틀이에요. "HH:mm" 은 "시(두 자리):분(두 자리)" 라는 뜻이에요. 예: "09:30"
    // 시간은 00:00 ~ 23:59 만 받는다. STRICT 가 없으면 "24:00" 을 그날 00:00 으로 바꿔서 받아 버린다
    // (STRICT 는 "틀을 엄격하게 지켜서, 있을 수 없는 시각은 거절하라"는 뜻이에요)
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm")
            .withResolverStyle(ResolverStyle.STRICT);

    // 아무도 이 클래스의 객체를 만들지 못하게 private 로 닫아 둔 빈 생성자예요.
    // 아래 메서드들은 모두 static 이라서 객체 없이 DateTexts.parseDate(...) 처럼 바로 불러요.
    private DateTexts() {
    }

    // ------------------------------------------------------------------------------
    // parseDate: 날짜 글자를 날짜 값으로
    // ------------------------------------------------------------------------------
    // [하는 일] "2026-12-09" 같은 글자를 LocalDate(날짜 상자)로 바꿔요.
    // [언제 불리나요] 컨트롤러가 요청에 실려 온 날짜 글자를 검사하고 바꿀 때요. 일정의 시작·종료 날짜도
    //   이 메서드로 읽어요.
    // [받는 것] text = 날짜 글자 (예: "2026-12-09"). 비어 있을 수도 있어요.
    // [돌려주는 것] 잘 읽었으면 날짜 값, 비었거나 모양이 틀렸거나 쓸 수 없는 해면 null
    public static LocalDate parseDate(String text) {
        // 글자 자체가 없으면 읽을 것이 없으니 null 로 돌려줘요.
        if (text == null) {
            return null;
        }
        // (문법) try { ... } catch (...) { ... } 는 "일단 해 보고, 문제가 생기면 catch 쪽을 해라"예요.
        try {
            // 글자를 날짜로 읽어요. 2026-02-30 처럼 없는 날짜면 여기서 예외가 나요.
            LocalDate date = LocalDate.parse(text);
            // 너무 먼 과거·미래 날짜는 DB에 넣을 수 없으니 막는다
            // (문법) 조건 ? A : B 는 "조건이 맞으면 A, 아니면 B"를 돌려주는 줄임 표현이에요.
            return isUsableYear(date.getYear()) ? date : null;
        } catch (DateTimeParseException e) {
            // 글자가 날짜 모양이 아니면 예외를 그대로 터뜨리지 않고 null 로 바꿔 알려요.
            return null;
        }
    }

    // ------------------------------------------------------------------------------
    // parseMonth: 달 글자를 달 값으로
    // ------------------------------------------------------------------------------
    // [하는 일] "2026-12" 같은 글자를 YearMonth(연도와 달 상자)로 바꿔요.
    // [언제 불리나요] 달력의 한 달 치를 불러올 때 어느 달인지 읽으려고 컨트롤러가 불러요.
    // [받는 것·돌려주는 것] 위의 parseDate 와 같은 방식이에요. 못 읽으면 null 이에요.
    public static YearMonth parseMonth(String text) {
        if (text == null) {
            return null;
        }
        try {
            YearMonth month = YearMonth.parse(text);
            // 위와 같이 쓸 수 없는 해는 거절해요.
            return isUsableYear(month.getYear()) ? month : null;
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    // 이 앱에서 쓰는 해: 1900년 ~ 2999년
    // 위 두 메서드와, 같은 폴더의 CalendarService(일정의 종료 날짜를 검사할 때)가 불러요. 앞에 private 이
    // 없어서 같은 폴더의 다른 파일에서도 쓸 수 있어요. (문법) && 는 "그리고"예요. 양쪽이 모두 맞아야 해요.
    static boolean isUsableYear(int year) {
        return year >= 1900 && year <= 2999;
    }

    // ------------------------------------------------------------------------------
    // parseTime: 시간 글자를 시각 값으로
    // ------------------------------------------------------------------------------
    // [하는 일] "09:30" 같은 글자를 LocalTime(시각 상자)으로 바꿔요.
    // [언제 불리나요] 일정의 시작·끝 시각 글자를 컨트롤러가 읽을 때요.
    // [돌려주는 것] 잘 읽었으면 시각 값, 비었거나 틀(위의 TIME)에 맞지 않으면 null
    public static LocalTime parseTime(String text) {
        if (text == null) {
            return null;
        }
        try {
            // 위에서 만든 엄격한 틀 TIME 으로 읽어요. "24:00" 이나 "9:5" 는 여기서 거절돼요.
            return LocalTime.parse(text, TIME);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------------------
    // formatTime: 시각 값을 시간 글자로
    // ------------------------------------------------------------------------------
    // [하는 일] 시각 값을 "09:30" 모양의 글자로 바꿔요. 화면에 돌려줄 답을 만들 때 쓰여요
    // (CalendarResponses 가 일정의 시작·끝 시각을 글자로 바꿀 때 불러요).
    // 시각이 없으면(null) 글자도 null 이에요. 끝나는 시각이 없는 일정이 있기 때문이에요.
    public static String formatTime(LocalTime time) {
        return time == null ? null : time.format(TIME);
    }

}
