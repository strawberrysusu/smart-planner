// ====================================================================================
// 이 파일 한눈에 보기: WeakPasswordTests.java
// ====================================================================================
// [한마디로]
// "너무 쉬운 비밀번호"를 걸러 내는 규칙이 약속대로 움직이는지, 비밀번호를 하나씩 넣어 보며
// 확인하는 테스트예요. 식당으로 치면, 입구의 확인 직원에게 쉬운 비밀번호 목록을 하나씩
// 내밀어 보고 전부 돌려보내는지, 괜찮은 비밀번호는 통과시키는지 보는 점검이에요.
//
// [왜 필요한가요]
// 예전에는 길이(8자 이상)만 봐서 12345678, aaaaaaaa, password1 도 가입할 수 있었어요 (독립 리뷰 D9).
// 규칙이 너무 느슨해지거나(쉬운 것이 통과) 너무 빡빡해지는(괜찮은 것이 거절) 일을 막아 줘요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 사람이 매번 눌러 보지 않아도 돼요.
//
// [이 파일이 확인하는 것]
// - 같은 글자나 짧은 묶음을 되풀이한 비밀번호는 거절돼요 (aaaaaaaa, 12121212).
// - 차례대로 이어지는 글자는 올라가는 쪽이든 내려가는 쪽이든 거절돼요 (12345678, 87654321).
// - 흔한 비밀번호와, 거기에 숫자나 기호만 붙인 것은 거절돼요 (password1, qwer1234).
// - 패턴이 아닌 비밀번호는 통과해요.
// - 가입 검사(validate)도 같은 규칙을 쓰되, 길이 검사가 먼저예요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → SignupValidator 의 passwordError, validate → WeakPasswords(쉬운 비밀번호를 가려내는 곳).
// 아래 세 거절 문장은 WeakPasswordApiTests 도 가져다 써요.
//
// [이 파일에 나오는 낯선 말]
// - assertThat(...): "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패(빨간색)해요.
// - null: "비어 있음"이에요. 여기서는 "문제가 없다"는 뜻으로 쓰여요.
// - record: 데이터를 담기만 하는 간단한 클래스예요. SignupRequest 가 가입 주문서 양식이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인처럼 회원 확인과 관련된
// 코드와 그 테스트를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - assertThat: 값이 기대한 것과 같은지 확인하는 도구
// - @Test: "이 메서드는 테스트"라는 이름표
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

// 너무 쉬운 비밀번호 규칙 (독립 리뷰 D9). 예전에는 길이(8자 이상)만 봐서 12345678, aaaaaaaa, password1 도 가입할 수 있었다.
// 가입과 비밀번호 바꾸기가 같은 규칙(SignupValidator.passwordError)을 쓴다. 스프링 없이 규칙만 확인한다
//
// 이 테스트는 @SpringBootTest 이름표가 없어서 스프링을 켜지 않아요. 그래서 아주 빨리 끝나요.
// 가짜 요청도 보내지 않고, 규칙을 담당하는 메서드를 바로 불러서 결과 문장을 확인해요.
class WeakPasswordTests {

    // 거절될 때 돌아오는 안내 문장 세 가지예요. WeakPasswords 에 적힌 문장과 글자까지 같아야 해요.
    // static final 은 "객체를 만들지 않고 쓸 수 있고(static), 한 번 정하면 바꿀 수 없다(final)"는 표시예요.
    // 접근 표시가 없어서 같은 폴더의 다른 테스트(WeakPasswordApiTests)도 가져다 쓸 수 있어요.
    // 같은 글자나 짧은 묶음이 되풀이될 때의 문장
    static final String REPEATED = "비밀번호가 너무 쉽습니다. 같은 글자나 짧은 묶음을 되풀이한 비밀번호(예: aaaaaaaa, 12121212)는 쓸 수 없습니다.";
    // 차례대로 이어지는 글자일 때의 문장
    static final String SEQUENCE = "비밀번호가 너무 쉽습니다. 차례대로 이어지는 글자(예: 12345678, abcdefgh, 87654321, qwertyui)는 쓸 수 없습니다.";
    // 흔한 비밀번호일 때의 문장
    static final String COMMON = "비밀번호가 너무 쉽습니다. 많이 쓰는 비밀번호(예: password, qwer1234, iloveyou)나 거기에 숫자·기호만 붙인 것은 쓸 수 없습니다.";

    // 비밀번호 하나를 규칙에 넣어 보는 도우미예요. 문제가 없으면 null, 있으면 안내 문장이 돌아와요.
    // 아래 테스트들이 매번 길게 쓰지 않으려고 짧은 이름(check)을 붙였어요.
    private static String check(String password) {
        return SignupValidator.passwordError(password);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 한 글자나 짧은 묶음을 되풀이한 비밀번호는 거절된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] aaaaaaaa, 12121212, abcabcab 같은 비밀번호에는 REPEATED 문장이 돌아와요.
    //   대소문자가 달라도, 한글이나 기호여도, 끝에 한 글자만 다르게 붙여도 같아요.
    // [왜 이 테스트가 있나요] 되풀이를 알아보는 규칙이 일부 모양만 잡고 놓치는 실수를 막아요.
    // [따라가 보기] 목록의 비밀번호를 하나씩 규칙에 넣어서, 모두 REPEATED 와 같은지 봐요.
    @Test
    void rejectsOneCharacterOrAShortBlockRepeated() {
        // 준비. 거절되어야 하는 비밀번호들을 글자들의 목록(배열)으로 만들어 둬요.
        String[] weak = { "aaaaaaaa", "AAAAAAAA", "11111111", "!!!!!!!!", "00000000", "가가가가가가가가",
                "12121212", "abababab", "abcabcab", "12341234", "qwerqwer", "aaaaaaa1", "1aaaaaaa", "aaaaaaaaaaaaaaaa" };
        // (문법) for (A : B) 는 B 안의 값을 하나씩 꺼내 A 에 담으면서 안의 코드를 되풀이해요.
        for (String password : weak) {
            // 확인. check 의 결과가 REPEATED 문장과 같아야 해요.
            // .as(password) 는 실패했을 때 "어느 비밀번호에서 틀렸는지" 이름을 붙여 보여 주는 거예요.
            assertThat(check(password)).as(password).isEqualTo(REPEATED);
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 차례대로 이어지는 글자는 올라가도 내려가도 거절된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 12345678, 87654321, abcdefgh, qwertyui(키보드 윗줄 차례) 같은 비밀번호에는
    //   SEQUENCE 문장이 돌아와요. 앞이나 뒤에 한 글자만 덧붙여도 마찬가지예요.
    // [왜 이 테스트가 있나요] 거꾸로 이어지는 것이나, 한 글자 덧붙여 슬쩍 피한 것을 놓치지 않으려고요.
    // [따라가 보기] 위와 같은 방식으로, 목록의 비밀번호가 모두 SEQUENCE 와 같은지 봐요.
    @Test
    void rejectsRunsInEitherDirection() {
        String[] weak = { "12345678", "123456789", "1234567890", "0123456789", "87654321", "9876543210", "78901234",
                "abcdefgh", "ABCDEFGH", "hgfedcba", "lmnopqrs", "qwertyui", "qwertyuiop", "asdfghjk", "poiuytre",
                "가나다라마바사아", "ㄱㄴㄷㄹㅁㅂㅅㅇ",
                // 앞이나 뒤에 한 글자만 덧붙인 것
                "a1234567", "1234567a", "12345678!", "abcdefg1", "Qwertyui!" };
        // 위와 같은 방식으로 하나씩 넣어 보며 확인해요.
        for (String password : weak) {
            assertThat(check(password)).as(password).isEqualTo(SEQUENCE);
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 흔한 비밀번호는 숫자나 기호를 붙여도 거절된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] password, qwer1234, iloveyou 같은 흔한 비밀번호와, 거기에 숫자나 기호를
    //   붙이거나 글자를 비슷한 기호로 바꾼 것(p@ssw0rd)에는 COMMON 문장이 돌아와요.
    //   한글을 영어 자판으로 친 것(dkssudgktpdy)과 우리 서비스 이름(planner123)도 포함이에요.
    // [왜 이 테스트가 있나요] 흔한 비밀번호 뒤에 "1" 만 붙여 규칙을 피하는 흔한 수법을 막아요.
    // [따라가 보기] 위와 같은 방식으로, 목록의 비밀번호가 모두 COMMON 과 같은지 봐요.
    @Test
    void rejectsCommonPasswordsAndThemWithDigitsOrSymbolsAdded() {
        // 준비. 거절되어야 하는 흔한 비밀번호들의 목록이에요.
        String[] weak = { "password", "Password", "PASSWORD1", "password1", "password123!", "p@ssw0rd", "passw0rd!",
                "qwer1234", "asdf1234!", "1q2w3e4r", "1q2w3e4r5t", "1qaz2wsx", "iloveyou", "iloveyou2", "abcd1234",
                "admin1234", "sunshine", "trustno1", "11223344", "dkssudgktpdy", "qlalfqjsgh", "비밀번호1234", "사랑해요1004",
                "planner123", "smartplanner!" };
        // 위와 같은 방식으로 하나씩 넣어 보며 확인해요.
        for (String password : weak) {
            assertThat(check(password)).as(password).isEqualTo(COMMON);
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 패턴이 아닌 비밀번호는 통과한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 쉬운 것과 비슷해 보여도 진짜 패턴이 아니면 거절하지 않아요. check 가 null
    //   (문제 없음)을 돌려줘요. 긴 문장, 한글, 이모지, 흔한 낱말에 다른 말을 길게 붙인 것이 그래요.
    // [왜 이 테스트가 있나요] 규칙이 너무 빡빡해져서 괜찮은 비밀번호까지 거절하는 실수를 막아요.
    // [따라가 보기] 목록의 비밀번호를 하나씩 넣어서, 모두 null 이 돌아오는지 봐요.
    @Test
    void acceptsPasswordsThatAreNotJustAPattern() {
        // 준비. 통과해야 하는 비밀번호들의 목록이에요.
        String[] fine = { "plan-test-77", "correct horse battery", "봄비내리는밤에우산","k9#Lm2qX", "my-dog-mango-2026",
                "password-manager-is-good", "1q2w3e4rDoggo", "abcdefgh9X", "Sunshine is warm", "13572468", "😀😃😄😁😆😅🤣😂" };
        for (String password : fine) {
            // isNull() 은 "비어 있어야 한다"는 확인이에요. 문제가 없으면 안내 문장도 없어요.
            assertThat(check(password)).as(password).isNull();
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 가입 검사도 길이 검사 다음에 같은 규칙을 쓴다
    // ------------------------------------------------------------------------------
    // [지키는 약속] SignupValidator 의 validate(가입 입력값 전체 검사)도 같은 규칙을 거쳐요.
    //   다만 길이 검사가 먼저라서, 너무 짧으면 쉬운지 보기 전에 길이 문장이 나와요.
    // [왜 이 테스트가 있나요] 가입 쪽 길에서 이 규칙이 빠져 버리거나, 검사 순서가 바뀌는 실수를 잡아요.
    // [따라가 보기]
    //   1) "12345678" 은 SEQUENCE, "password1" 은 COMMON 문장이 돌아와요.
    //   2) "aaaaaaa"(7자)는 쉬운 비밀번호이기 전에 짧아서 길이 문장이 돌아와요.
    //   3) 괜찮은 비밀번호로는 null(문제 없음)이 돌아와요.
    // 가입 검사(validate)도 같은 규칙을 거친다. 길이 검사가 먼저라 짧으면 길이 문장이 나온다
    @Test
    void signupUsesTheSameRuleAfterTheLengthCheck() {
        // new SignupRequest(...) 는 가입 주문서(이메일, 비밀번호, 닉네임)를 하나 만드는 거예요.
        // 비밀번호 칸만 바꿔 가며 validate 에 넣어 보고, 돌아온 문장을 확인해요.
        assertThat(SignupValidator.validate(new SignupRequest("a@example.com", "12345678", "수수"))).isEqualTo(SEQUENCE);
        assertThat(SignupValidator.validate(new SignupRequest("a@example.com", "password1", "수수"))).isEqualTo(COMMON);
        // 7자라서 쉬운 비밀번호 규칙보다 먼저 길이 규칙에 걸려요.
        assertThat(SignupValidator.validate(new SignupRequest("a@example.com", "aaaaaaa", "수수")))
                .isEqualTo("비밀번호는 8자 이상이어야 합니다.");
        // 괜찮은 비밀번호이고 이메일과 닉네임도 맞으니 문제가 없어서 null 이에요.
        assertThat(SignupValidator.validate(new SignupRequest("a@example.com", "plan-test-77", "수수"))).isNull();
    }

}
