// 연습 5 정답. 일정 하나 만들기
//
// ① String title;
//    LocalDate date;
//    LocalTime startTime;
// ② this.title = title;
//    this.date = date;
//    this.startTime = startTime;
// ③ startTime + " " + title
// ④ new Schedule("치과 예약", LocalDate.of(2026, 12, 9), LocalTime.of(14, 0))
// ⑤ s.line()

import java.time.LocalDate;
import java.time.LocalTime;

public class Answer5Schedule {

    static class Schedule {

        // ① 일정 하나가 가지고 있을 칸 세 개다.
        String title;
        LocalDate date;
        LocalTime startTime;

        Schedule(String title, LocalDate date, LocalTime startTime) {
            // ② 왼쪽 this.title 은 내 칸이고, 오른쪽 title 은 방금 받은 값이다.
            this.title = title;
            this.date = date;
            this.startTime = startTime;
        }

        String line() {
            // ③ 14시 0분은 글자로 이으면 "14:00" 이 된다.
            return date.getMonthValue() + "월 " + date.getDayOfMonth() + "일 " + startTime + " " + title;
        }
    }

    public static void main(String[] args) {
        // ④ new 로 일정 하나를 만들고, 그것을 s 라는 이름으로 부른다.
        Schedule s = new Schedule("치과 예약", LocalDate.of(2026, 12, 9), LocalTime.of(14, 0));

        // ⑤ s 가 가진 line() 을 부른다. 점(.)은 "s 의" 라는 뜻이다.
        System.out.println(s.line());   // 12월 9일 14:00 치과 예약
    }
}
