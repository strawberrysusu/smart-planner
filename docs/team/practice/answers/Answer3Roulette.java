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
