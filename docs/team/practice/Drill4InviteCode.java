// 연습 4. 초대 코드 만들기
//
// 사이트에서 하는 일: 팀을 만들면 팀원에게 보낼 초대 코드를 무작위로 만든다.
// 쓰는 것: 반복문, 무작위 숫자, 글자 하나 꺼내기, 글자 이어 붙이기
//
// 하는 법: /* ① */ 처럼 번호가 적힌 자리를 지우고 알맞은 코드를 적는다.
//
// 힌트: 문자열.length() 는 글자 수를 돌려준다.
//       문자열.charAt(0) 은 첫 글자를 돌려준다. 자리는 0부터 센다.
//       code.append(글자) 는 code 뒤에 글자를 붙인다.
//       code.toString() 은 지금까지 붙인 것을 문자열로 돌려준다.

import java.util.Random;

public class Drill4InviteCode {

    // 코드에 쓸 글자들이다. 헷갈리는 글자(숫자 0과 영어 O, 숫자 1과 영어 I)는 뺐다.
    static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    // 여섯 글자짜리 코드를 만들어 돌려준다.
    static String makeCode(Random random) {
        StringBuilder code = new StringBuilder();

        // ① 여섯 번 반복한다.
        for (/* ① */) {
            // ② LETTERS 안에서 무작위 자리 하나를 고른다.
            int index = /* ② */;
            // ③ 그 자리의 글자를 code 뒤에 붙인다.
            code.append(/* ③ */);
        }

        // ④ 완성된 코드를 문자열로 돌려준다.
        return /* ④ */;
    }

    public static void main(String[] args) {
        Random random = new Random();
        String code = makeCode(random);

        System.out.println(code);            // 예: K7Q2MX (실행할 때마다 달라진다)
        System.out.println(code.length());   // 6
    }
}
