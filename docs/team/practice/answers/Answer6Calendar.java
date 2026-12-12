// 이 파일 한눈에 보기: Answer6Calendar.java
//
// 달력 첫 주에 왜 빈칸이 있을까요?
// print는 줄을 바꾸지 않고 이어 써요. printf의 %2d는 정수를 최소 두 칸 너비에 맞춰요. println()은 줄을 바꿔요.
// 첫 줄의 5일까지 쓴 자리는 2 + 5 = 7개예요. 다음 날짜인 6일부터 새 줄을 시작해요.
// 2024년 2월로 바꾸면 29일까지 보여야 해요. 윤년 판단은 LocalDate의 lengthOfMonth가 맡아요.
//
// 결과를 확인한 다음 Drill6Calendar.java에서 같은 동작을 직접 만들어 보세요.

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
