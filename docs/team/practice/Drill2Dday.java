// 이 파일 한눈에 보기: Drill2Dday.java
//
// 두 날짜를 어떤 순서로 넣을까요?
// 2026년 12월 9일을 오늘로 고정해서 내일 실행해도 똑같이 비교할 수 있어요.
// LocalDate는 시각 없이 연·월·일을 담아요. 두 날짜 사이에 자정을 몇 번 지나는지 생각해 봐요.
// 9일에서 6일로 가려면 3일을 거슬러 올라가서 계산 결과는 -3이에요.
// 이 연습에서는 당일을 "D-DAY", 3일 전을 "D+3"으로 출력해요.
// 실제 목표 화면의 "D-day", "3일 지남"과 뜻이 같아요. 여기서는 파일 아래의 출력 예시에 맞춰요.
//
// 처음이라면 answers/Answer2Dday.java를 먼저 실행해 보세요. 이 파일은 번호가 있는 칸을 채워 완성해요.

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
