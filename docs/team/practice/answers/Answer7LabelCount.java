// 이 파일 한눈에 보기: Answer7LabelCount.java
//
// 같은 이름을 다시 만나면 기존 합계에 더해요
// Map<String, Integer>는 이름은 문자열로, 개수는 정수로 보관한다는 약속이에요.
// LinkedHashMap을 쓰면 처음 새 이름을 추가한 순서대로 결과를 읽을 수 있어요. 같은 키의 값을 바꿔도 순서를 유지해요.
// 마지막 반복문의 e는 이름과 개수가 함께 든 한 쌍이에요. 출력한 개수들을 더하면 처음 labels의 크기와 같아요.
// 데이 3일, 나이트 2일, 오프 1일, 휴가 1일을 더하면 총 7일이에요.
// 이 연습은 예전 달력의 합계 표시를 참고했어요. 지금은 지운 frontend/src/CalendarPage.tsx를 Git 이력에서 열고
// '라벨마다 이번 달'을 찾으면 예전 화면은 라벨 번호와 날짜로 횟수를 센 걸 볼 수 있어요.
//
// 결과를 확인한 다음 Drill7LabelCount.java에서 같은 동작을 직접 만들어 보세요.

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
