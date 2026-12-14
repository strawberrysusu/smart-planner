// 이 파일 한눈에 보기: Drill8ScheduleStore.java
//
// 한 번 저장한 일정을 어떻게 다시 찾을까요?
// 제목이 같은 일정도 있을 수 있어요. 그래서 저장할 때 각 일정에 겹치지 않는 번호(id)를 줘요.
// 종이에 1번·2번을 적고 main이 add, rename, remove를 부를 때 실제 목록이 어떻게 바뀌는지 그려 보세요.
// 찾지 못함을 null로 돌려줄 때, false로 답할 때, 예외를 던질 때를 구별해요. 이 실습의 목록은 종료하면 사라져요.
//
// 처음이라면 answers/Answer8ScheduleStore.java를 먼저 실행해 보세요. 이 파일은 번호가 있는 칸을 채워 완성해요.

// 연습 8. 일정 저장소 만들기
//
// 사이트에서 하는 일: 일정을 넣고, 찾고, 고치고, 지운다. 규칙에 어긋나면 막는다.
//                    실제 사이트는 DB에 담지만, 여기서는 목록에 담는다.
// 쓰는 것: 클래스, 목록(ArrayList), 반복문, if, 오류 던지기(throw)
//
// 하는 법: /* ① */ 처럼 번호가 적힌 자리를 지우고 알맞은 코드를 적는다.
//
// 힌트: throw new IllegalArgumentException("글자") 는 "이건 안 된다"고 알리고 하던 일을 멈춘다.
//       main 의 try { } catch { } 가 그것을 받아서 "막힘: 글자" 를 찍는다.
//       목록.add(것) 은 목록에 넣고, 목록.remove(것) 은 목록에서 뺀다.
//       찾지 못했다는 표시로 null 을 쓴다. 같은지 볼 때는 == 를 쓴다.

import java.util.ArrayList;
import java.util.List;

public class Drill8ScheduleStore {

    // 일정 하나다. 번호와 제목을 가진다.
    static class Schedule {
        long id;
        String title;

        Schedule(long id, String title) {
            this.id = id;
            this.title = title;
        }
    }

    // DB 대신 목록에 일정을 담아 두는 저장소다.
    static class ScheduleStore {
        List<Schedule> schedules = new ArrayList<>();
        long nextId = 1;

        // 일정을 하나 넣고, 넣은 일정을 돌려준다.
        Schedule add(String title) {
            // ① 제목이 비어 있으면 넣지 않고 오류를 던진다.
            //    오류에 담을 글자는 "제목을 적어 주세요" 로 한다.
            if (title.isBlank()) {
                throw /* ① */;
            }

            Schedule s = new Schedule(nextId, title);

            // ② 다음 일정이 다른 번호를 받도록 nextId 를 1 올린다.
            /* ② */

            // ③ 만든 일정을 목록에 넣는다.
            /* ③ */

            return s;
        }

        // 번호로 일정을 찾는다. 없으면 null 을 돌려준다.
        Schedule find(long id) {
            for (Schedule s : schedules) {
                // ④ 번호가 같으면 그 일정을 돌려준다.
                if (/* ④ */) {
                    return s;
                }
            }
            return null;
        }

        // 번호로 일정을 찾아 제목을 바꾼다. 없는 번호면 오류를 던진다.
        void rename(long id, String newTitle) {
            Schedule s = find(id);

            // ⑤ 찾지 못했으면 오류를 던진다.
            if (/* ⑤ */) {
                throw new IllegalArgumentException("없는 일정이에요: " + id);
            }

            s.title = newTitle;
        }

        // 번호로 일정을 지운다. 지웠으면 true, 없었으면 false 를 돌려준다.
        boolean remove(long id) {
            Schedule s = find(id);
            if (s == null) {
                return false;
            }

            // ⑥ 목록에서 그 일정을 뺀다.
            /* ⑥ */

            return true;
        }
    }

    public static void main(String[] args) {
        ScheduleStore store = new ScheduleStore();

        Schedule a = store.add("치과 예약");
        Schedule b = store.add("스터디 모임");
        System.out.println(a.id + " " + a.title);          // 1 치과 예약
        System.out.println(b.id + " " + b.title);          // 2 스터디 모임

        store.rename(1, "치과 예약 (변경)");
        System.out.println(store.find(1).title);            // 치과 예약 (변경)

        System.out.println(store.remove(2));                // true
        System.out.println(store.remove(2));                // false
        System.out.println(store.schedules.size());         // 1

        try {
            store.add("   ");
        } catch (IllegalArgumentException e) {
            System.out.println("막힘: " + e.getMessage());   // 막힘: 제목을 적어 주세요
        }

        try {
            store.rename(99, "없는 것");
        } catch (IllegalArgumentException e) {
            System.out.println("막힘: " + e.getMessage());   // 막힘: 없는 일정이에요: 99
        }
    }
}
