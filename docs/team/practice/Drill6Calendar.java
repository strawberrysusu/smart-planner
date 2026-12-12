// 이 파일 한눈에 보기: Drill6Calendar.java
//
// 달력 첫 주에 왜 빈칸이 있을까요?
// 한 주를 일요일부터 일곱 칸으로 그려요. 1일이 화요일이면 앞에 일·월 두 칸을 비워요.
// %는 나눗셈의 나머지예요. 7칸, 14칸처럼 나머지가 0인 자리에서 한 줄을 끝내면 돼요.
// 2026년 12월을 그릴 때 첫 주 토요일은 5일이에요. 첫 줄에 빈칸이 몇 개였는지 떠올려 보세요.
//
// 처음이라면 answers/Answer6Calendar.java를 먼저 실행해 보세요. 이 파일은 번호가 있는 칸을 채워 완성해요.

// 연습 6. 한 달 달력 찍기
//
// 사이트에서 하는 일: 캘린더 화면이 한 달 달력을 그린다.
// 쓰는 것: 반복문 두 개, 날짜에서 요일 구하기, 나머지(%) 계산
//
// 하는 법: /* ① */ 처럼 번호가 적힌 자리를 지우고 알맞은 코드를 적는다.
//
// 힌트: 날짜.lengthOfMonth() 는 그 달이 며칠까지 있는지 돌려준다.
//       날짜.getDayOfWeek().getValue() 는 월요일 1, 화요일 2, ... 일요일 7 을 돌려준다.
//       7로 나눈 나머지(% 7)를 구하면 일요일이 0, 월요일이 1, ... 토요일이 6 이 된다.
//       달력은 한 줄에 일곱 칸이다. 앞의 빈칸 수와 날짜를 더한 값이
//       7로 나누어떨어지면 그 날이 토요일이다.

import java.time.LocalDate;

public class Drill6Calendar {

    static void printMonth(int year, int month) {
        System.out.println(year + "년 " + month + "월");
        System.out.println("일 월 화 수 목 금 토");

        // 그 달의 1일이다.
        LocalDate first = LocalDate.of(year, month, 1);

        // ① 그 달이 며칠까지 있는지 구한다.
        int lastDay = /* ① */;

        // ② 1일이 무슨 요일인지 숫자로 구한다. 일요일 0, 월요일 1, ... 토요일 6.
        int startCol = /* ② */;

        // ③ 1일 앞의 빈칸을 startCol 번 찍는다.
        for (/* ③ */) {
            System.out.print("   ");
        }

        // 1일부터 마지막 날까지 찍는다.
        for (int day = 1; day <= lastDay; day++) {
            // 날짜를 두 칸에 맞춰 찍고 한 칸 띈다.
            System.out.printf("%2d ", day);

            // ④ 방금 찍은 날이 토요일이면 줄을 바꾼다.
            if (/* ④ */) {
                System.out.println();
            }
        }
        System.out.println();
    }

    public static void main(String[] args) {
        printMonth(2026, 12);
    }
}

// 나와야 하는 모습
//
// 2026년 12월
// 일 월 화 수 목 금 토
//        1  2  3  4  5
//  6  7  8  9 10 11 12
// 13 14 15 16 17 18 19
// 20 21 22 23 24 25 26
// 27 28 29 30 31
