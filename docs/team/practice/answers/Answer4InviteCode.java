// 연습 4 정답. 초대 코드 만들기
//
// ① int i = 0; i < 6; i++
// ② random.nextInt(LETTERS.length())
// ③ LETTERS.charAt(index)
// ④ code.toString()

import java.util.Random;

public class Answer4InviteCode {

    static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    static String makeCode(Random random) {
        StringBuilder code = new StringBuilder();

        // ① i 가 0부터 5까지 돌아서 모두 여섯 번이다.
        for (int i = 0; i < 6; i++) {
            // ② LETTERS 의 글자 수만큼의 범위에서 자리 하나를 뽑는다.
            int index = random.nextInt(LETTERS.length());
            // ③ 그 자리의 글자 하나를 꺼내 뒤에 붙인다.
            code.append(LETTERS.charAt(index));
        }

        // ④ StringBuilder 에 모은 것을 문자열로 바꿔 돌려준다.
        return code.toString();
    }

    public static void main(String[] args) {
        Random random = new Random();
        String code = makeCode(random);

        System.out.println(code);            // 예: K7Q2MX (실행할 때마다 달라진다)
        System.out.println(code.length());   // 6
    }
}
