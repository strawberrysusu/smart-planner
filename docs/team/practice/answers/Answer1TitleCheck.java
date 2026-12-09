// 연습 1 정답. 제목 검사
//
// ① title.isBlank()
// ② title.length() > 30
// ③ true

public class Answer1TitleCheck {

    static boolean isValidTitle(String title) {
        // ① 비어 있거나 공백뿐이면 isBlank() 가 true 다.
        if (title.isBlank()) {
            return false;
        }
        // ② 글자 수가 30보다 크면 막는다. 딱 30자는 통과한다.
        if (title.length() > 30) {
            return false;
        }
        // ③ 두 검사를 모두 지났으니 저장해도 된다.
        return true;
    }

    public static void main(String[] args) {
        System.out.println(isValidTitle("치과 예약"));       // true
        System.out.println(isValidTitle(""));                // false
        System.out.println(isValidTitle("   "));             // false
        System.out.println(isValidTitle("가".repeat(30)));   // true
        System.out.println(isValidTitle("가".repeat(31)));   // false
    }
}
