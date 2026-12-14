// 이 파일 한눈에 보기: Answer5Schedule.java
//
// 설계도와 실제 일정 구별하기
// main에서 new Schedule(...)을 만나면 괄호 안 값 세 개를 왼쪽부터 생성자에 넘겨요.
// 생성자는 새 일정의 제목·날짜·시각을 채워요. 생성이 끝나면 s로 그 객체를 가리킬 수 있어요.
// line은 저장된 세 값을 읽어 한 줄로 조립해요. title을 "면접"으로 바꾸면 날짜와 시각은 그대로 남는지 살펴봐요.
//
// 결과를 확인한 다음 Drill5Schedule.java에서 같은 동작을 직접 만들어 보세요.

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
