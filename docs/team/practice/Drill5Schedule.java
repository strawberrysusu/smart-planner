// 이 파일 한눈에 보기: Drill5Schedule.java
//
// 설계도와 실제 일정 구별하기
// Schedule은 어떤 칸과 동작이 있는지 정의하는 클래스예요. new로 만든 개별 일정이 객체예요.
// 일정을 두 개 만들면 제목 칸도 각각 생겨요. 시작 시각만 같아도 서로 다른 일정이에요.
// LocalDate는 날짜, LocalTime은 시각을 보관해요. 화면에 보여 줄 때 글자로 이어 봐요.
//
// 처음이라면 answers/Answer5Schedule.java를 먼저 실행해 보세요. 이 파일은 번호가 있는 칸을 채워 완성해요.

// 연습 5. 일정 하나 만들기
//
// 사이트에서 하는 일: 일정 하나에 제목, 날짜, 시작 시각을 담아 둔다.
// 쓰는 것: 클래스, 필드, 생성자, 객체 만들기
//
// 하는 법: /* ① */ 처럼 번호가 적힌 자리를 지우고 알맞은 코드를 적는다.
//          ① 과 ② 는 세 줄씩 들어간다.
//
// 힌트: 필드는 "자료형 이름;" 으로 만든다. 예: String title;
//       생성자 안에서 this.title = title; 은 받은 값을 내 칸에 넣는다는 뜻이다.
//       객체는 new 로 만든다. 예: new Schedule(제목, 날짜, 시각)
//       LocalDate.of(2026, 12, 9) 는 날짜, LocalTime.of(14, 0) 은 14시 0분이다.

import java.time.LocalDate;
import java.time.LocalTime;

public class Drill5Schedule {

    // 일정 하나를 담는 틀이다.
    static class Schedule {

        // ① 제목(String), 날짜(LocalDate), 시작 시각(LocalTime)을 담을 칸 세 개를 만든다.
        //    이름은 title, date, startTime 으로 한다.
        /* ① */

        // 값을 받아서 칸에 넣는 생성자다.
        Schedule(String title, LocalDate date, LocalTime startTime) {
            // ② 받은 값 세 개를 위에서 만든 칸에 하나씩 넣는다.
            /* ② */
        }

        // 화면에 보일 한 줄을 만든다. 예: 12월 9일 14:00 치과 예약
        String line() {
            // ③ 시작 시각, 빈칸 하나, 제목을 차례로 이어 붙인다.
            return date.getMonthValue() + "월 " + date.getDayOfMonth() + "일 " + /* ③ */;
        }
    }

    public static void main(String[] args) {
        // ④ 2026년 12월 9일 14시 0분, 제목이 "치과 예약"인 일정을 하나 만든다.
        Schedule s = /* ④ */;

        // ⑤ 만든 일정의 line() 을 불러서 출력한다.
        System.out.println(/* ⑤ */);   // 12월 9일 14:00 치과 예약
    }
}
