// 이 파일 한눈에 보기: Answer4InviteCode.java
//
// 한 글자씩 모아 초대 코드를 만들어요
// static final로 정한 LETTERS는 여러 호출에서 함께 읽는 고정된 재료예요.
// StringBuilder는 만들고 있는 문자열을 보관해요. 매번 새로 만드는 곳이 반복문 밖인지 확인해 보세요.
// 같은 문자열이 다시 나올 수도 있어요. 여기선 문자열만 만들어 보고, 실제 초대 코드 발급과 중복 처리는 TeamService에서 확인해요.
//
// 결과를 확인한 다음 Drill4InviteCode.java에서 같은 동작을 직접 만들어 보세요.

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

        System.out.println(code);            // K7Q2MX는 한 가지 예예요. 아래 줄의 길이가 6인지 확인해요.
        System.out.println(code.length());   // 6
    }
}
