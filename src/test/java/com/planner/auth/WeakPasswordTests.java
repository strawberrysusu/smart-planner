package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

// 너무 쉬운 비밀번호 규칙 (독립 리뷰 D9). 예전에는 길이(8자 이상)만 봐서 12345678, aaaaaaaa, password1 도 가입할 수 있었다.
// 가입과 비밀번호 바꾸기가 같은 규칙(SignupValidator.passwordError)을 쓴다. 스프링 없이 규칙만 확인한다
class WeakPasswordTests {

    static final String REPEATED = "비밀번호가 너무 쉽습니다. 같은 글자나 짧은 묶음을 되풀이한 비밀번호(예: aaaaaaaa, 12121212)는 쓸 수 없습니다.";
    static final String SEQUENCE = "비밀번호가 너무 쉽습니다. 차례대로 이어지는 글자(예: 12345678, abcdefgh, 87654321, qwertyui)는 쓸 수 없습니다.";
    static final String COMMON = "비밀번호가 너무 쉽습니다. 많이 쓰는 비밀번호(예: password, qwer1234, iloveyou)나 거기에 숫자·기호만 붙인 것은 쓸 수 없습니다.";

    private static String check(String password) {
        return SignupValidator.passwordError(password);
    }

    @Test
    void rejectsOneCharacterOrAShortBlockRepeated() {
        String[] weak = { "aaaaaaaa", "AAAAAAAA", "11111111", "!!!!!!!!", "00000000", "가가가가가가가가",
                "12121212", "abababab", "abcabcab", "12341234", "qwerqwer", "aaaaaaa1", "1aaaaaaa", "aaaaaaaaaaaaaaaa" };
        for (String password : weak) {
            assertThat(check(password)).as(password).isEqualTo(REPEATED);
        }
    }

    @Test
    void rejectsRunsInEitherDirection() {
        String[] weak = { "12345678", "123456789", "1234567890", "0123456789", "87654321", "9876543210", "78901234",
                "abcdefgh", "ABCDEFGH", "hgfedcba", "lmnopqrs", "qwertyui", "qwertyuiop", "asdfghjk", "poiuytre",
                "가나다라마바사아", "ㄱㄴㄷㄹㅁㅂㅅㅇ",
                // 앞이나 뒤에 한 글자만 덧붙인 것
                "a1234567", "1234567a", "12345678!", "abcdefg1", "Qwertyui!" };
        for (String password : weak) {
            assertThat(check(password)).as(password).isEqualTo(SEQUENCE);
        }
    }

    @Test
    void rejectsCommonPasswordsAndThemWithDigitsOrSymbolsAdded() {
        String[] weak = { "password", "Password", "PASSWORD1", "password1", "password123!", "p@ssw0rd", "passw0rd!",
                "qwer1234", "asdf1234!", "1q2w3e4r", "1q2w3e4r5t", "1qaz2wsx", "iloveyou", "iloveyou2", "abcd1234",
                "admin1234", "sunshine", "trustno1", "11223344", "dkssudgktpdy", "qlalfqjsgh", "비밀번호1234", "사랑해요1004",
                "planner123", "smartplanner!" };
        for (String password : weak) {
            assertThat(check(password)).as(password).isEqualTo(COMMON);
        }
    }

    @Test
    void acceptsPasswordsThatAreNotJustAPattern() {
        String[] fine = { "plan-test-77", "correct horse battery", "봄비내리는밤에우산","k9#Lm2qX", "my-dog-mango-2026",
                "password-manager-is-good", "1q2w3e4rDoggo", "abcdefgh9X", "Sunshine is warm", "13572468", "😀😃😄😁😆😅🤣😂" };
        for (String password : fine) {
            assertThat(check(password)).as(password).isNull();
        }
    }

    // 가입 검사(validate)도 같은 규칙을 거친다. 길이 검사가 먼저라 짧으면 길이 문장이 나온다
    @Test
    void signupUsesTheSameRuleAfterTheLengthCheck() {
        assertThat(SignupValidator.validate(new SignupRequest("a@example.com", "12345678", "수수"))).isEqualTo(SEQUENCE);
        assertThat(SignupValidator.validate(new SignupRequest("a@example.com", "password1", "수수"))).isEqualTo(COMMON);
        assertThat(SignupValidator.validate(new SignupRequest("a@example.com", "aaaaaaa", "수수")))
                .isEqualTo("비밀번호는 8자 이상이어야 합니다.");
        assertThat(SignupValidator.validate(new SignupRequest("a@example.com", "plan-test-77", "수수"))).isNull();
    }

}
