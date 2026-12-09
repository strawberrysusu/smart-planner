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
