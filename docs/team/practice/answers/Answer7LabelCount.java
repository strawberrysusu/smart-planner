// 연습 7 정답. 라벨별 개수 세기
//
// ① String label : labels
// ② counts.getOrDefault(label, 0)
// ③ counts.put(label, before + 1);
// ④ e.getKey() + " " + e.getValue()

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Answer7LabelCount {

    static Map<String, Integer> countLabels(List<String> labels) {
        Map<String, Integer> counts = new LinkedHashMap<>();

        // ① 목록에서 하나씩 꺼내 label 에 담으며 끝까지 돈다.
        for (String label : labels) {
            // ② "데이"가 처음 나왔을 때는 아직 없으니 0 이 나온다. 두 번째에는 1 이 나온다.
            int before = counts.getOrDefault(label, 0);

            // ③ 같은 이름으로 다시 넣으면 값이 새 것으로 바뀐다.
            counts.put(label, before + 1);
        }
        return counts;
    }

    public static void main(String[] args) {
        List<String> labels = List.of("데이", "나이트", "데이", "오프", "나이트", "데이", "휴가");
        Map<String, Integer> counts = countLabels(labels);

        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            // ④ 이름과 개수 사이에 빈칸 하나를 넣어 잇는다.
            System.out.println(e.getKey() + " " + e.getValue());
        }
    }
}
