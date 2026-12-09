// 연습 6 정답. 한 달 달력 찍기
//
// ① first.lengthOfMonth()
// ② first.getDayOfWeek().getValue() % 7
// ③ int i = 0; i < startCol; i++
// ④ (startCol + day) % 7 == 0

import java.time.LocalDate;

public class Answer6Calendar {

    static void printMonth(int year, int month) {
        System.out.println(year + "년 " + month + "월");
        System.out.println("일 월 화 수 목 금 토");

        LocalDate first = LocalDate.of(year, month, 1);

        // ① 2026년 12월은 31 이 나온다.
        int lastDay = first.lengthOfMonth();

        // ② getValue() 는 월 1 ... 일 7 이다. % 7 을 하면 일요일만 0 으로 바뀐다.
        //    2026년 12월 1일은 화요일이라 2 가 나온다.
        int startCol = first.getDayOfWeek().getValue() % 7;

        // ③ 일요일, 월요일 자리를 비우려고 빈칸을 두 번 찍는다.
        for (int i = 0; i < startCol; i++) {
            System.out.print("   ");
        }

        for (int day = 1; day <= lastDay; day++) {
            System.out.printf("%2d ", day);

            // ④ 앞의 빈칸 수와 날짜를 더하면 "이번 줄까지 모두 몇 칸을 썼는지"가 된다.
            //    그 수가 7로 나누어떨어지면 한 줄이 꽉 찼다는 뜻이다.
            if ((startCol + day) % 7 == 0) {
                System.out.println();
            }
        }
        System.out.println();
    }

    public static void main(String[] args) {
        printMonth(2026, 12);
    }
}
