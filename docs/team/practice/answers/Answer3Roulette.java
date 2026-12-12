// 이 파일 한눈에 보기: Answer3Roulette.java
//
// 메뉴 5개에서 왜 5번을 뽑을 수 없을까요?
// Random을 밖에서 만들어 pick에 전달해요. 호출할 때마다 목록과 번호를 고르는 도구를 받아 한 메뉴를 반환해요.
// for 괄호 안을 왼쪽부터 시작값, 계속할 조건, 한 바퀴 끝에 할 일로 나눠 읽어요. i++는 i를 1 늘려요.
// 이 예제는 메뉴가 하나 이상이라고 가정해요. 메뉴가 0개라면 nextInt(0)은 예외가 나요.
// 여기서는 '라면' 다음에 또 '라면'이 나올 수 있어요. 실제 추천 화면은 후보가 둘 이상이면
// 방금 고른 항목의 번호를 기억해 다음 한 번은 그 항목을 빼요. frontend/src/roulette.ts의 pickItem을 보세요.
//
// 결과를 확인한 다음 Drill3Roulette.java에서 같은 동작을 직접 만들어 보세요.

// 연습 3 정답. 룰렛 뽑기
//
// ① items.size()
// ② random.nextInt(size)
// ③ items.get(index)
// ④ int i = 0; i < 3; i++

import java.util.List;
import java.util.Random;

public class Answer3Roulette {

    static String pick(List<String> items, Random random) {
        // ① 목록에 들어 있는 개수다. 여기서는 5 다.
        int size = items.size();
        // ② nextInt(5) 는 0, 1, 2, 3, 4 중 하나를 돌려준다. 5 는 나오지 않는다.
        int index = random.nextInt(size);
        // ③ 자리는 0부터 세므로 0~4 가 목록의 다섯 개와 딱 맞는다.
        return items.get(index);
    }

    public static void main(String[] args) {
        List<String> menus = List.of("김치찌개", "돈가스", "비빔밥", "라면", "초밥");
        Random random = new Random();

        // ④ i 가 0, 1, 2 일 때 돌아서 모두 세 번이다.
        for (int i = 0; i < 3; i++) {
            System.out.println("오늘 저녁은 " + pick(menus, random));
        }
    }
}
