// 이 파일 한눈에 보기: Drill1TitleCheck.java
//
// 제목은 어떤 순서로 검사할까요?
// title은 검사할 문자열이에요. ""는 글자가 없고 "   "에는 공백 세 칸이 있어요. isBlank()는 둘 다 참이에요.
// if는 괄호 안 조건이 참일 때만 중괄호 안으로 들어가요. return을 만나면 바로 호출한 자리로 돌아가요.
// "가".repeat(3)을 실행하면 "가가가"가 돼요. 아래 main에서는 50개와 51개를 만들어 검사해요.
// 50개도 막혔다면 '초과'와 '이상'을 구분했는지 확인해요.
//
// 처음이라면 answers/Answer1TitleCheck.java를 먼저 실행해 보세요. 이 파일은 번호가 있는 칸을 채워 완성해요.

// 연습 1. 제목 검사
//
// 사이트에서 하는 일: 일정 제목이 비어 있거나 50자를 넘으면 저장을 막는다.
// 쓰는 것: if, 글자 수 세기
//
// 하는 법: /* ① */ 처럼 번호가 적힌 자리를 지우고 알맞은 코드를 적는다.
//          다 채우면 빨간 줄이 사라진다. main 왼쪽의 ▶ 를 눌러 실행한다.
//
// 힌트: 문자열.isBlank() 는 비어 있거나 공백뿐이면 true 를 돌려준다.
//       문자열.length()는 이 예제의 한글 '가' 한 글자를 1로 세요. 이모지는 종류에 따라 달라요.

public class Drill1TitleCheck {

    // 제목을 받아서, 저장해도 되면 true, 안 되면 false 를 돌려준다.
    static boolean isValidTitle(String title) {
        // ① 제목이 비어 있으면(공백만 있어도) 막는다.
        if (/* ① */) {
            return false;
        }
        // ② 제목이 50자를 넘으면 막는다.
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
        System.out.println(isValidTitle("가".repeat(50)));   // true  (딱 50자)
        System.out.println(isValidTitle("가".repeat(51)));   // false (51자)
    }
}
