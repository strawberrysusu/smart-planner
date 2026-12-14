// ====================================================================================
// 이 파일 한눈에 보기: RepeatRule.java
// ====================================================================================
// [한마디로]
// "매일 / 매주 / 매월 반복"을 달력의 날짜 목록으로 바꿔 주는 계산 규칙이에요.
// 식당으로 치면 "이 메뉴를 12월 말까지 매주 월·수에 내 주세요"라는 부탁을 받아서,
// 실제로 어느 날짜들에 내야 하는지 달력에 하나씩 동그라미를 치는 직원이에요.
//
// [왜 필요한가요]
// 반복 일정은 "규칙 하나"로 두지 않고, 날짜마다 일정을 하나씩 따로 만들어 저장해요.
// 그러려면 먼저 "어느 날짜들이냐"를 정확히 계산해야 하고, 너무 많이 만들어지지 않게
// 막아야 해요. 그 계산과 제한이 모두 이 파일에 모여 있어요.
//
// [사이트에서 언제 실행되나요]
// 일정 도구 창의 "반복 일정"에서 주기와 종료일을 고르고 "반복 적용"을 누르면,
// RepeatService 의 create 메서드가 이 파일의 plan 을 불러요. (frontend/src/review/RepeatPanel.tsx)
//
// [앞뒤로 이어지는 파일]
// RepeatService 의 create → 이 파일의 plan → DateTexts(날짜 글자 읽기), CalendarRuleException(거절 신호)
//
// [이 파일에 나오는 낯선 말]
// - enum: 정해진 몇 가지 값만 가질 수 있는 종류예요. 여기서는 매일, 매주, 매월 셋이에요.
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 400 은 보낸 내용이 잘못됐다는 뜻이에요.
// - static: 객체를 만들지 않고도 쓸 수 있다는 표시예요. final: 한 번 정하면 바꿀 수 없다는 표시예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 calendar 폴더 안의 repeat 폴더(패키지)에 있어요. 반복 일정에 관한 코드만 모아 둔 곳이에요.
package com.planner.calendar.repeat;

// [가져오기(import)]
// - ChronoUnit: 두 날짜 사이가 며칠인지 세는 자바 기본 도구
// - TreeSet: 같은 값을 한 번만 담고, 작은 값부터 순서대로 정리해 주는 상자
// - HttpStatus: 200, 400 같은 응답 번호에 이름을 붙여 둔 목록
// - CalendarRuleException: 일정 규칙에 어긋났을 때 던지는 "문제가 생겼다" 신호
// - DateTexts: "2026-12-09" 같은 날짜 글자를 날짜 값으로 바꿔 주는 도구
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import org.springframework.http.HttpStatus;
import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.DateTexts;

// 날짜를 미리 전부 계산해서 목록으로 만들어 두는 반복 규칙이에요. 종료일도 포함하고, 끝이 있는
// (무한히 이어지지 않는) 반복이에요. 처음 고른 일정(원본)은 언제나 0번째 회차로 목록의 맨 앞에 남아요.
//
// (문법) final class 는 "이 클래스를 물려받아 고쳐 쓸 수 없다"는 표시예요.
// 앞에 public 이 없어서 같은 폴더(repeat)의 파일만 쓸 수 있어요.
final class RepeatRule {
    // 반복 주기의 종류예요. DAILY 는 매일, WEEKLY 는 매주(요일을 골라요), MONTHLY 는 매월(같은 날짜)이에요.
    enum Frequency { DAILY, WEEKLY, MONTHLY }
    // MAX_COUNT: 원본을 포함해 만들 수 있는 최대 횟수(100회)예요. 한 번에 일정이 너무 많이 생기지 않게 막아요.
    // MAX_DAYS: 시작일부터 종료일까지 허용하는 최대 일수(366일)예요. 약 1년이에요.
    static final int MAX_COUNT = 100, MAX_DAYS = 366;
    // 계산 결과를 담는 상자예요. dates = 일정이 생길 날짜들(원본 포함), weekdayText = 고른 요일을
    // "1,3" 처럼 쉼표로 이은 글자, until = 반복 종료일이에요.
    record Plan(List<LocalDate> dates, String weekdayText, LocalDate until) {}

    // ------------------------------------------------------------------------------
    // plan: 반복 날짜 계산하기
    // ------------------------------------------------------------------------------
    // [하는 일] 시작일부터 종료일까지 주기와 요일에 맞는 날짜를 모두 찾아서 Plan 으로 돌려줘요.
    // [언제 불리나요] RepeatService 의 create 메서드가 "반복 적용" 요청을 처리할 때 불러요.
    // [받는 것] start = 원본 일정의 날짜, frequency = 주기, end = 종료일 글자(예: "2026-12-31"),
    //   weekdays = 요일 번호 목록(월요일 1 ~ 일요일 7, 매주일 때만 써요)
    // [돌려주는 것] 잘 됐으면 Plan. 규칙에 어긋나면 400 예외를 던져요.
    // [예로 따라가 보기]
    //   12월 1일(화) 원본을 "매주, 화·목, 12월 10일까지"로 반복하면
    //   1) 종료일과 요일이 규칙 안에 있는지 확인해요.
    //   2) 12월 2일부터 10일까지 하루씩 보면서 화요일이나 목요일인 날만 골라요.
    //   3) 맨 앞에 원본(12월 1일)을 두고 3일, 8일, 10일을 이어서 날짜 목록을 만들어요.
    static Plan plan(LocalDate start, Frequency frequency, String end, List<Integer> weekdays) {
        // 1단계. 종료일 글자를 날짜로 바꿔요. 글자가 틀리면 null 이 돼요.
        LocalDate until = DateTexts.parseDate(end);
        // 주기가 없거나, 종료일이 없거나, 시작일 다음 날보다 이르거나, 366일 이상 멀면 거절해요.
        // (문법) || 는 "또는"이에요. 하나라도 맞으면 전체가 맞아요. ! 는 "아니다"예요.
        if (frequency == null || until == null || !until.isAfter(start)
                || ChronoUnit.DAYS.between(start, until) >= MAX_DAYS) {
            throw bad("반복 종료일은 시작일 다음 날부터 시작일 포함 366일 안에서 선택해 주세요.");
        }
        // 2단계. 요일 목록을 확인해요. 비어 있으면(null) 빈 목록으로 바꿔서 아래에서 편하게 써요.
        if (weekdays == null) weekdays = List.of();
        // 요일은 7개를 넘으면 안 되고, 각각 1부터 7 사이의 숫자여야 해요.
        // (문법) 화살표 -> 는 이름 없이 짧게 쓴 메서드(람다)예요. anyMatch 는 "하나라도 조건에 맞는가"예요.
        if (weekdays.size() > 7 || weekdays.stream().anyMatch(n -> n == null || n < 1 || n > 7))
            throw bad("요일은 월요일(1)부터 일요일(7)까지 선택해 주세요.");
        // 같은 요일이 두 번 들어와도 한 번만 남기고, 작은 번호부터 정렬해요.
        var days = new TreeSet<>(weekdays);
        // 매주(WEEKLY)일 때만 요일이 한 개 이상 있어야 하고, 매일·매월일 때는 요일이 없어야 해요.
        // 왼쪽 "매주인가"와 오른쪽 "요일이 비어 있지 않은가"가 서로 다르면 거절해요.
        if ((frequency == Frequency.WEEKLY) != !days.isEmpty()) throw bad("매주 반복일 때만 요일을 한 개 이상 선택해 주세요.");
        // 3단계. 날짜 목록을 만들어요. 원본 날짜가 언제나 맨 앞(0번째 회차)에 들어가요.
        var dates = new ArrayList<LocalDate>();
        dates.add(start);
        // 시작일 다음 날부터 종료일까지 하루씩 넘어가며 살펴봐요.
        for (LocalDate d = start.plusDays(1); !d.isAfter(until); d = d.plusDays(1)) {
            // 이 날짜를 목록에 넣을지 주기마다 다르게 정해요.
            // 매일은 모두 넣고, 매주는 고른 요일일 때, 매월은 시작일과 매달의 날짜가 같을 때 넣어요.
            // 매월은 31일 원본이면 31일이 없는 달을 건너뛰어요.
            boolean include = switch (frequency) {
                case DAILY -> true;
                case WEEKLY -> days.contains(d.getDayOfWeek().getValue());
                case MONTHLY -> d.getDayOfMonth() == start.getDayOfMonth();
            };
            // 넣기로 한 날짜는 목록에 더해요.
            if (include) dates.add(d);
            // 원본 포함 100개를 넘기면 거기서 멈추고 거절해요. 끝없이 계산하지 않게 막는 장치예요.
            if (dates.size() > MAX_COUNT) throw bad("원본을 포함해 최대 100회까지 생성할 수 있어요. 종료일을 앞당겨 주세요.");
        }
        // 4단계. 원본 하나뿐이면 반복할 회차가 없는 거라서 거절해요.
        if (dates.size() < 2) throw bad("기간 안에 추가할 회차가 없어요.");
        // 날짜 목록(수정할 수 없는 복사본), 요일 글자("1,3" 모양), 종료일을 한 상자에 담아 돌려줘요.
        return new Plan(List.copyOf(dates), String.join(",", days.stream().map(Object::toString).toList()), until);
    }
    // 400(보낸 내용이 잘못됐어요) 신호를 만들어 돌려주는 짧은 도우미예요. 위에서 throw bad("...") 로 써요.
    // 안내 문장은 그대로 화면에 보여요.
    static CalendarRuleException bad(String msg) { return new CalendarRuleException(HttpStatus.BAD_REQUEST, msg); }
}
