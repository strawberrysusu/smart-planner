// 연습 1. 제목 검사
//
// 사이트에서 하는 일: 일정 제목이 비어 있거나 30자를 넘으면 저장을 막는다.
// 쓰는 것: if, 글자 수 세기
//
// 하는 법: /* ① */ 처럼 번호가 적힌 자리를 지우고 알맞은 코드를 적는다.
//          다 채우면 빨간 줄이 사라진다. main 왼쪽의 ▶ 를 눌러 실행한다.
//
// 힌트: 문자열.isBlank() 는 비어 있거나 공백뿐이면 true 를 돌려준다.
//       문자열.length() 는 글자 수를 돌려준다.

public class Drill1TitleCheck {

    // 제목을 받아서, 저장해도 되면 true, 안 되면 false 를 돌려준다.
    static boolean isValidTitle(String title) {
        // ① 제목이 비어 있으면(공백만 있어도) 막는다.
        if (/* ① */) {
            return false;
        }
        // ② 제목이 30자를 넘으면 막는다.
        if (/* ② */) {
            return false;
        }
        // ③ 여기까지 왔으면 저장해도 된다.
        return /* ③ */;
    }

    public static void main(String[] args) {
        System.out.println(isValidTitle("치과 예약"));       // true
        System.out.println(isValidTitle(""));                // false
        System.out.println(isValidTitle("   "));             // false
        System.out.println(isValidTitle("가".repeat(30)));   // true  (딱 30자)
        System.out.println(isValidTitle("가".repeat(31)));   // false (31자)
    }
}
