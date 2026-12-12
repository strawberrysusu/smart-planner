// 이 파일 한눈에 보기: Answer1TitleCheck.java
//
// 제목은 어떤 순서로 검사할까요?
// 맨 아래 main에서 첫 줄을 읽어요. println은 괄호 안의 결과를 한 줄 출력해요.
// 그 결과를 얻으려면 먼저 isValidTitle을 실행해야 하므로 위쪽의 메서드로 잠깐 이동해요.
// 입력이 "치과 예약"이면 두 조건이 모두 거짓이라 마지막 true가 출력돼요. 이 출력은 저장 허용 여부예요.
// 실제로 DB에 일정을 넣지는 않아요. CalendarController의 validate는 추가로 보이지 않는 문자와 이모지도 다뤄요.
//
// 결과를 확인한 다음 Drill1TitleCheck.java에서 같은 동작을 직접 만들어 보세요.

// 연습 1 정답. 제목 검사
//
// ① title.isBlank()
// ② title.length() > 50
// ③ true

public class Answer1TitleCheck {

    // static은 이 연습에서 객체를 먼저 만들지 않고도 main이 이 메서드를 부를 수 있게 해요.
    // boolean은 답이 둘 중 하나라는 뜻이에요. true면 허용, false면 거절이에요.
    // isValidTitle은 우리가 정한 동작 이름, (String title)은 받아 쓸 문자열 하나의 종류와 이름이에요.
    static boolean isValidTitle(String title) {
        // ① 비어 있거나 공백뿐이면 isBlank() 가 true 다.
        if (title.isBlank()) {
            return false;
        }
        // ② 글자 수가 50보다 크면 막는다. 딱 50자는 통과한다.
        if (title.length() > 50) {
            return false;
        }
        // ③ 두 검사를 모두 지났으니 저장해도 된다.
        return true;
    }

    // 실행하면 여기서 시작해요. public은 밖에서 접근 가능, void는 결과값을 돌려주지 않는다는 뜻이에요.
    // String[]은 문자열 여러 개를 담는 배열이고 args는 그 이름이에요. 이 예제는 실행할 때 받은 인자를 쓰지 않아요.
    public static void main(String[] args) {
        System.out.println(isValidTitle("치과 예약"));       // true
        System.out.println(isValidTitle(""));                // false
        System.out.println(isValidTitle("   "));             // false
        // "가".repeat(3)이 "가가가"를 만들듯이, 아래에서는 먼저 '가'를 50개 이어요.
        // 그렇게 만든 문자열을 isValidTitle이 title로 받아요. 따옴표나 repeat라는 글자는 길이에 들어가지 않아요.
        System.out.println(isValidTitle("가".repeat(50)));   // true
        System.out.println(isValidTitle("가".repeat(51)));   // false
    }
}
