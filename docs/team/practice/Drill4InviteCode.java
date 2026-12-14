// 이 파일 한눈에 보기: Drill4InviteCode.java
//
// 한 글자씩 모아 초대 코드를 만들어요
// 가능한 글자를 모은 문자열에서 자리 하나를 뽑고, 그 자리 글자를 결과 뒤에 붙여요.
// 0번째가 A라면 0, 0, 1을 세 번 뽑았을 때 중간 결과가 A → AA → AAB로 변해요.
// 반복한 횟수와 서로 다른 글자 수는 달라요. 같은 문자가 들어가도 괜찮아요.
//
// 처음이라면 answers/Answer4InviteCode.java를 먼저 실행해 보세요. 이 파일은 번호가 있는 칸을 채워 완성해요.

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

        System.out.println(code);            // K7Q2MX처럼 여섯 글자가 나와요. 우연히 같은 코드가 다시 나올 수도 있어요.
        System.out.println(code.length());   // 6
    }
}
