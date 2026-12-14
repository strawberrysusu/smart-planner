// 이 파일 한눈에 보기: Answer8ScheduleStore.java
//
// 한 번 저장한 일정을 어떻게 다시 찾을까요?
// 변수 a와 목록의 첫 번째 칸은 같은 일정 객체를 가리켜요. rename이 찾은 일정의 title을 고치면 a.title로도 바뀐 값이 보여요.
// remove(2)를 두 번 호출할 때 첫 번째에는 삭제할 대상이 있고, 두 번째에는 없어요. 번호를 새로 매기지 않아요.
// throw는 현재 흐름을 중단해요. 아래 try에서 문제가 나면 catch가 예외를 받아 안내를 출력해요.
// 실제 앱은 ScheduleRepository를 통해 DB를 사용하고 삭제한 일정도 한동안 휴지통에서 복원할 수 있어요.
//
// 결과를 확인한 다음 Drill8ScheduleStore.java에서 같은 동작을 직접 만들어 보세요.

// 연습 8 정답. 일정 저장소 만들기
//
// ① new IllegalArgumentException("제목을 적어 주세요")
// ② nextId = nextId + 1;
// ③ schedules.add(s);
// ④ s.id == id
// ⑤ s == null
// ⑥ schedules.remove(s);

import java.util.ArrayList;
import java.util.List;

public class Answer8ScheduleStore {

    static class Schedule {
        long id;
        String title;

        Schedule(long id, String title) {
            this.id = id;
            this.title = title;
        }
    }

    static class ScheduleStore {
        List<Schedule> schedules = new ArrayList<>();
        long nextId = 1;

        Schedule add(String title) {
            // ① 규칙에 어긋나면 저장하기 전에 먼저 막는다. 서버가 하는 일이 이것이다.
            if (title.isBlank()) {
                throw new IllegalArgumentException("제목을 적어 주세요");
            }

            Schedule s = new Schedule(nextId, title);

            // ② 번호를 올려 두지 않으면 모든 일정이 1번이 된다.
            nextId = nextId + 1;

            // ③ 목록에 넣어야 나중에 찾을 수 있다.
            schedules.add(s);

            return s;
        }

        Schedule find(long id) {
            for (Schedule s : schedules) {
                // ④ 왼쪽은 목록에서 꺼낸 일정의 번호, 오른쪽은 찾으려는 번호다.
                if (s.id == id) {
                    return s;
                }
            }
            return null;
        }

        void rename(long id, String newTitle) {
            Schedule s = find(id);

            // ⑤ find 가 null 을 돌려줬다면 그 번호의 일정이 없다는 뜻이다.
            if (s == null) {
                throw new IllegalArgumentException("없는 일정이에요: " + id);
            }

            s.title = newTitle;
        }

        boolean remove(long id) {
            Schedule s = find(id);
            if (s == null) {
                return false;
            }

            // ⑥ 찾은 일정을 목록에서 뺀다.
            schedules.remove(s);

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
