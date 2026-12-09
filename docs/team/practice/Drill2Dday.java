// 연습 2. 남은 날 계산
//
// 사이트에서 하는 일: 목표 화면에서 목표 날짜까지 며칠 남았는지 보여 준다.
// 쓰는 것: 날짜 두 개의 차이 구하기, if, 글자 이어 붙이기
//
// 하는 법: /* ① */ 처럼 번호가 적힌 자리를 지우고 알맞은 코드를 적는다.
//
// 힌트: ChronoUnit.DAYS.between(앞 날짜, 뒤 날짜) 는 두 날짜 사이의 날 수를 돌려준다.
//       글자와 숫자는 + 로 이어 붙일 수 있다. "D-" + 9 는 "D-9" 가 된다.

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public class Drill2Dday {

    // 오늘과 목표 날짜를 받아서 남은 날 수를 돌려준다.
    static long daysLeft(LocalDate today, LocalDate goalDate) {
        // ① 오늘부터 목표 날짜까지 며칠인지 구한다.
        return /* ① */;
    }

    // 남은 날 수를 화면에 보일 글자로 바꾼다.
    static String label(long days) {
        // ② 남은 날이 0이면 "D-DAY" 다.
        if (/* ② */) {
            return "D-DAY";
        }
        // ③ 남은 날이 0보다 크면 "D-9" 처럼 만든다.
        if (days > 0) {
            return /* ③ */;
        }
        // ④ 이미 지났으면 "D+3" 처럼 만든다. 이때 days 는 -3 이다.
        return /* ④ */;
    }

    public static void main(String[] args) {
        LocalDate today = LocalDate.of(2026, 12, 9);
        System.out.println(label(daysLeft(today, LocalDate.of(2026, 12, 18))));   // D-9
        System.out.println(label(daysLeft(today, LocalDate.of(2026, 12, 9))));    // D-DAY
        System.out.println(label(daysLeft(today, LocalDate.of(2026, 12, 6))));    // D+3
    }
}
