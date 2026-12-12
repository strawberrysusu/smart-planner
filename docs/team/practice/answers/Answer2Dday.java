// 이 파일 한눈에 보기: Answer2Dday.java
//
// 같은 날짜 두 개도 순서가 중요해요
// daysLeft가 만든 long(정수)을 label이 받아 String(글자)으로 바꿔요. 계산과 표시를 나누면 표현을 따로 바꿀 수 있어요.
// 예를 들어 label(daysLeft(9일, 6일))은 먼저 -3을 구하고 나서 "D+"와 3을 이어요.
// 목표일을 다음 해 1월 1일로 바꿔 보세요. 일 숫자끼리만 빼면 월 경계를 처리할 수 없다는 걸 알 수 있어요.
//
// 결과를 확인한 다음 Drill2Dday.java에서 같은 동작을 직접 만들어 보세요.

// 연습 2 정답. 남은 날 계산
//
// ① ChronoUnit.DAYS.between(today, goalDate)
// ② days == 0
// ③ "D-" + days
// ④ "D+" + (-days)

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public class Answer2Dday {

    static long daysLeft(LocalDate today, LocalDate goalDate) {
        // ① 앞에 오늘, 뒤에 목표 날짜를 넣는다. 순서를 바꾸면 부호가 뒤집힌다.
        return ChronoUnit.DAYS.between(today, goalDate);
    }

    static String label(long days) {
        // ② 같은지 볼 때는 = 하나가 아니라 == 를 쓴다.
        if (days == 0) {
            return "D-DAY";
        }
        // ③ 글자 뒤에 숫자를 + 로 붙이면 한 줄의 글자가 된다.
        if (days > 0) {
            return "D-" + days;
        }
        // ④ days 가 -3 이므로 앞에 - 를 붙여 3 으로 바꾼 뒤 붙인다.
        return "D+" + (-days);
    }

    public static void main(String[] args) {
        LocalDate today = LocalDate.of(2026, 12, 9);
        System.out.println(label(daysLeft(today, LocalDate.of(2026, 12, 18))));   // D-9
        System.out.println(label(daysLeft(today, LocalDate.of(2026, 12, 9))));    // D-DAY
        System.out.println(label(daysLeft(today, LocalDate.of(2026, 12, 6))));    // D+3
    }
}
