// 이 파일 한눈에 보기: Drill7LabelCount.java
//
// 같은 이름을 다시 만나면 기존 합계에 더해요
// List에는 이름이 여러 번 나와요. Map은 이름 하나(키)마다 지금까지의 횟수(값) 하나만 기억해요.
// 처음 세 개 데이, 나이트, 데이를 읽은 뒤 종이에 '데이 2, 나이트 1'을 적고 나머지를 따라가 봐요.
// 아직 기록이 없는 이름은 몇 번 나온 것으로 시작하면 좋을지 생각해 보세요.
//
// 처음이라면 answers/Answer7LabelCount.java를 먼저 실행해 보세요. 이 파일은 번호가 있는 칸을 채워 완성해요.

// 연습 7. 라벨별 개수 세기
//
// 예전 달력 위에 보이던 라벨별 횟수를 직접 계산해 봐요. 현재 달력에서 이 합계를 찾을 필요는 없어요.
// 아래 예시에서는 하루마다 라벨을 하나씩 붙였어요. 7일 중 '데이'가 붙은 날은 며칠인지 세어 보세요.
// 쓰는 것: Map(이름표와 값을 짝지어 담는 것), 목록을 하나씩 도는 반복문
//
// 하는 법: /* ① */ 처럼 번호가 적힌 자리를 지우고 알맞은 코드를 적는다.
//
// 힌트: for (String x : 목록) 은 목록에서 하나씩 꺼내 x 에 담으며 돈다.
//       map.getOrDefault(이름, 0) 은 그 이름의 값을 돌려준다. 아직 없으면 0 을 돌려준다.
//       map.put(이름, 값) 은 그 이름에 값을 넣는다. 이미 있으면 새 값으로 바꾼다.
//       e.getKey() 는 이름, e.getValue() 는 값이다.

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Drill7LabelCount {

    // 라벨 목록을 받아서, 라벨마다 몇 번 나오는지 센다.
    static Map<String, Integer> countLabels(List<String> labels) {
        // 라벨 이름과 개수를 짝지어 담는다. LinkedHashMap 은 넣은 순서를 기억한다.
        Map<String, Integer> counts = new LinkedHashMap<>();

        // ① labels 에서 라벨을 하나씩 꺼내며 돈다. 꺼낸 것의 이름은 label 로 한다.
        for (/* ① */) {
            // ② 이 라벨이 지금까지 몇 번 나왔는지 꺼낸다. 처음 나온 라벨이면 0 으로 친다.
            int before = /* ② */;

            // ③ 하나 더한 값을 다시 넣는다.
            /* ③ */
        }
        return counts;
    }

    public static void main(String[] args) {
        List<String> labels = List.of("데이", "나이트", "데이", "오프", "나이트", "데이", "휴가");
        Map<String, Integer> counts = countLabels(labels);

        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            // ④ "데이 3" 처럼 이름, 빈칸 하나, 개수를 이어서 찍는다.
            System.out.println(/* ④ */);
        }
    }
}

// 나와야 하는 모습
//
// 데이 3
// 나이트 2
// 오프 1
// 휴가 1
