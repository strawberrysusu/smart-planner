// 이 파일 한눈에 보기: Drill3Roulette.java
//
// 메뉴 5개에서 왜 5번을 뽑을 수 없을까요?
// List는 순서가 있는 목록이에요. 첫 번째 칸의 번호(인덱스)는 0, 마지막 칸은 '개수에서 1을 뺀 값'이에요.
// 먼저 종이에 0 김치찌개, 1 돈가스처럼 적어 보세요. 랜덤은 번호 하나를 무작위로 고르는 데만 써요.
// 목록을 매번 그대로 쓰므로 같은 결과가 두 번 연달아 나와도 정상이에요.
// 실제 추천 화면은 후보가 둘 이상이면 바로 전에 나온 항목을 이번 추첨에서 빼요.
//
// 처음이라면 answers/Answer3Roulette.java를 먼저 실행해 보세요. 이 파일은 번호가 있는 칸을 채워 완성해요.

// 연습 3. 룰렛 뽑기
//
// 사이트에서 하는 일: 룰렛 화면에서 저녁 메뉴 목록 중 하나를 무작위로 뽑는다.
// 쓰는 것: 목록(List), 무작위 숫자(Random), 반복문
//
// 하는 법: /* ① */ 처럼 번호가 적힌 자리를 지우고 알맞은 코드를 적는다.
//
// 힌트: 목록.size() 는 들어 있는 개수를 돌려준다.
//       random.nextInt(5) 는 0, 1, 2, 3, 4 중 하나를 돌려준다.
//       목록.get(2) 는 세 번째 것을 돌려준다. 자리는 0부터 센다.

import java.util.List;
import java.util.Random;

public class Drill3Roulette {

    // 목록에서 하나를 무작위로 뽑아 돌려준다.
    static String pick(List<String> items, Random random) {
        // ① 목록에 몇 개가 들어 있는지 구한다.
        int size = /* ① */;
        // ② 0부터 size - 1 사이의 숫자를 무작위로 하나 뽑는다.
        int index = /* ② */;
        // ③ 그 자리에 있는 것을 꺼내 돌려준다.
        return /* ③ */;
    }

    public static void main(String[] args) {
        List<String> menus = List.of("김치찌개", "돈가스", "비빔밥", "라면", "초밥");
        Random random = new Random();

        // ④ 세 번 뽑아서 출력한다.
        for (/* ④ */) {
            System.out.println("오늘 저녁은 " + pick(menus, random));
        }
        // 나와야 하는 모습: "오늘 저녁은 ..." 이 세 줄 나온다.
        // 메뉴는 실행할 때마다 달라진다.
    }
}
