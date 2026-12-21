// ====================================================================================
// 이 파일 한눈에 보기: MeetingWindow.java
// ====================================================================================
// [한마디로]
// "언제부터 언제까지"라는 시간 구간 하나를 담는 작은 상자예요. 일정이나 찾는 시간대를
// 같은 모양으로 바꿔서, 두 구간이 겹치는지 한 번에 비교하게 해 줘요. 달력에 그은 막대 하나 같은 거예요.
//
// [왜 필요한가요]
// 일정은 하루짜리, 밤을 넘기는 일정, 여러 날 일정, 종일 일정, 끝나는 시간을 모르는 일정이 섞여 있어요.
// 이 모양이 제각각이면 겹침 검사를 할 때마다 경우를 다 따져야 해요. 먼저 구간 하나로 통일하면
// 겹치는지 보는 일은 overlaps 메서드 하나로 끝나요.
//
// [사이트에서 언제 실행되나요]
// "팀원과 시간 맞추기"에서 "공통 30분 빈 시간 찾기"나 "이 일정 충돌 확인"을 누를 때 CollabService 가 써요.
//
// [앞뒤로 이어지는 파일]
// CollabService(slots, check, busy 메서드) → 이 파일
// 일정의 날짜와 시간 칸은 calendar 폴더의 Schedule 에서 와요.
//
// [이 파일에 나오는 낯선 말]
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
// - LocalDate / LocalTime / LocalDateTime: 날짜만 / 시각만 / 날짜와 시각을 함께 담는 자바 기본 도구
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar.collab 폴더(패키지)에 있어요.
// 일정 위에서 팀원과 약속을 잡고 시간을 맞추는 일(팀 일정 도구)을 모아 둔 폴더예요.
package com.planner.calendar.collab;

// [가져오기(import)]
// java.time.* : 날짜와 시간을 다루는 자바 기본 도구 묶음이에요. (* 는 그 폴더의 것을 모두 가져온다는 뜻)
import java.time.*;

// 시간 구간 하나예요. start 는 시작 순간, end 는 끝나는 순간이에요.
// (문법) record 에 칸 이름만 적으면 start() 와 end() 로 값을 읽는 메서드도 자바가 만들어 줘요.
// 구간은 "start 부터 end 직전까지"로 봐요. end 와 딱 맞닿은 다음 일정은 겹친 것으로 치지 않아요.
record MeetingWindow(LocalDateTime start, LocalDateTime end) {
    static MeetingWindow of(LocalDate date, LocalTime start, LocalDate last, LocalTime end, boolean allDay) {
        // 1단계. 끝나는 날짜를 정해요. 종료 날짜가 있으면 그것을 쓰고, 없으면 시작한 날이에요.
        // (문법) a == null ? x : y 는 "a 가 비어 있으면 x, 아니면 y"예요.
        LocalDate finalDate = last == null ? date : last;
        // 2단계. 종료 날짜가 없는데 끝 시각이 시작 시각보다 이르면 밤을 넘기는 일정이에요.
        // 그래서 끝나는 날짜를 다음 날로 바꿔요. (isBefore 는 "더 이르다"인지 묻는 메서드예요)
        if (last == null && end != null && end.isBefore(start)) finalDate = date.plusDays(1);
        LocalDateTime midnight = finalDate.plusDays(1).atStartOfDay();
        LocalDateTime until;
        if (end == null) {
            // 종료 시각이 없으면 달력과 같이 최대 한 시간만 막고 자정에서 끊는다.
            LocalDateTime hourLater = finalDate.atTime(start).plusHours(1);
            until = hourLater.isBefore(midnight) ? hourLater : midnight;
        } else {
            until = allDay ? midnight : finalDate.atTime(end);
        }
        return new MeetingWindow(date.atTime(start),until);
    }
    // 종료 시각이 없는 부재 일정은 한 시간 대신 자정까지 막는다.
    MeetingWindow untilMidnight() {
        return new MeetingWindow(start, start.toLocalDate().plusDays(1).atStartOfDay());
    }
    // ------------------------------------------------------------------------------
    // overlaps: 다른 구간과 겹치는지
    // ------------------------------------------------------------------------------
    // [하는 일] 이 구간과 b 구간이 시간상 한 순간이라도 겹치면 true(맞음), 아니면 false(아님)를 돌려줘요.
    // [언제 불리나요] CollabService 의 busy 메서드와 slots 메서드가 불러요.
    // [예] 09:00~09:30 과 09:30~10:00 은 맞닿기만 하므로 겹치지 않아요. 09:00~10:00 과 09:30~10:30 은 겹쳐요.
    // 두 구간이 겹칠 조건은 "내 시작이 상대의 끝보다 이르고, 상대의 시작이 내 끝보다 이르다"예요.
    boolean overlaps(MeetingWindow b) { return start.isBefore(b.end) && b.start.isBefore(end); }
}
