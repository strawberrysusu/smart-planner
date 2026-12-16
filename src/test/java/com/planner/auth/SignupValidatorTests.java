package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SignupValidatorTests {

    private static String validate(String email, String password, String nickname) {
        return SignupValidator.validate(new SignupRequest(email, password, nickname));
    }

    @Test
    void acceptsNormalInput() {
        assertThat(validate("a@example.com", "plan-test-77", "수수")).isNull();
        assertThat(validate("  A@Example.com  ", "plan-test-77", "  수수  ")).isNull();
    }

    @Test
    void rejectsMissingValues() {
        assertThat(SignupValidator.validate(null)).isEqualTo("입력값을 확인해 주세요.");
        assertThat(validate(null, "plan-test-77", "수수")).isEqualTo("입력값을 확인해 주세요.");
        assertThat(validate("a@example.com", null, "수수")).isEqualTo("입력값을 확인해 주세요.");
        assertThat(validate("a@example.com", "plan-test-77", null)).isEqualTo("입력값을 확인해 주세요.");
        assertThat(validate("a@example.com", "plan-test-77", "   ")).isEqualTo("입력값을 확인해 주세요.");
        assertThat(validate("a@example.com", "        ", "수수")).isEqualTo("입력값을 확인해 주세요.");
    }

    @Test
    void rejectsBadEmail() {
        String message = "이메일 형식이 올바르지 않습니다.";
        assertThat(validate("no-at-sign.com", "plan-test-77", "수수")).isEqualTo(message);
        assertThat(validate("@example.com", "plan-test-77", "수수")).isEqualTo(message);
        assertThat(validate("a@b@example.com", "plan-test-77", "수수")).isEqualTo(message);
        assertThat(validate("a@nodot", "plan-test-77", "수수")).isEqualTo(message);
        assertThat(validate("a@.com", "plan-test-77", "수수")).isEqualTo(message);
        assertThat(validate("a@example.", "plan-test-77", "수수")).isEqualTo(message);
        assertThat(validate("a b@example.com", "plan-test-77", "수수")).isEqualTo(message);
        assertThat(validate("한글@example.com", "plan-test-77", "수수")).isEqualTo(message);
        assertThat(validate("a​@example.com", "plan-test-77", "수수")).isEqualTo(message);
    }

    @Test
    void rejectsBrokenDomainsAndLocalParts() {
        String message = "이메일 형식이 올바르지 않습니다.";
        String[] bad = {
                "a@b..com", "a@.example.com", "a@b/.com", "a@-example.com", "a@example-.com", "a@example.c",
                "a@example.123", ".a@example.com", "a.@example.com", "a..b@example.com", "a@example..",
                "a@@example.com", "a@exam_ple.com", "a!b@example.com", "a@" + "x".repeat(64) + ".com" };
        for (String email : bad) {
            assertThat(validate(email, "plan-test-77", "수수")).as(email).isEqualTo(message);
        }
    }

    @Test
    void acceptsUsualAddresses() {
        String[] good = { "first.last+tag@sub.example.co.kr", "a_b%c-d@ex-ample.com", "A@Example.COM", "a1@b2.io" };
        for (String email : good) {
            assertThat(validate(email, "plan-test-77", "수수")).as(email).isNull();
        }
    }

    @Test
    void rejectsTooLongEmail() {
        String email = "a".repeat(89) + "@example.com";
        assertThat(email).hasSize(101);
        assertThat(validate(email, "plan-test-77", "수수")).isEqualTo("이메일은 100자 이하여야 합니다.");
    }

    @Test
    void rejectsShortPassword() {
        assertThat(validate("a@example.com", "1234567", "수수")).isEqualTo("비밀번호는 8자 이상이어야 합니다.");
    }

    @Test
    void rejectsPasswordLongerThan72Bytes() {
        String message = "비밀번호가 너무 깁니다. (영문 72자, 한글 24자 이하)";
        String english = "plan-test-77-".repeat(6);
        assertThat(validate("a@example.com", english.substring(0, 72), "수수")).isNull();
        assertThat(validate("a@example.com", english.substring(0, 73), "수수")).isEqualTo(message);
        String korean = "봄여름가을겨울하늘바다숲산강들꽃나무돌물불흙바람";
        assertThat(korean.codePointCount(0, korean.length())).isEqualTo(24);
        assertThat(validate("a@example.com", korean, "수수")).isNull();
        assertThat(validate("a@example.com", korean + "별", "수수")).isEqualTo(message);
        assertThat(validate("a@example.com", "a".repeat(73), "수수")).isEqualTo(message);
    }

    @Test
    void rejectsLongNickname() {
        assertThat(validate("a@example.com", "plan-test-77", "가".repeat(20))).isNull();
        assertThat(validate("a@example.com", "plan-test-77", "가".repeat(21))).isEqualTo("닉네임은 1~20자로 입력해 주세요.");
    }

    @Test
    void countsLettersAsPeopleSeeThem() {
        assertThat(validate("a@example.com", "😀".repeat(4), "수수")).isEqualTo("비밀번호는 8자 이상이어야 합니다.");
        assertThat(validate("a@example.com", "😀😃😄😁😆😅🤣😂", "수수")).isNull();
        assertThat(validate("a@example.com", "plan-test-77", "𠮷")).isNull();
        assertThat(validate("a@example.com", "plan-test-77", "가" + "😀".repeat(19))).isNull();
        assertThat(validate("a@example.com", "plan-test-77", "가" + "😀".repeat(20))).isEqualTo("닉네임은 1~20자로 입력해 주세요.");
    }

    @Test
    void hangulFillerIsNotALetter() {
        String message = "닉네임에는 글자나 숫자가 하나 이상 있어야 합니다.";
        for (String filler : new String[] { "ㅤ", "ᅟ", "ᅠ", "ﾠ", "ㅤㅤ" }) {
            assertThat(validate("a@example.com", "plan-test-77", filler)).as(filler).isEqualTo(message);
        }
        assertThat(validate("a@example.com", "plan-test-77", "ㅤ수수")).isNull();
    }

    @Test
    void rejectsNicknameWithoutLetterOrDigit() {
        String message = "닉네임에는 글자나 숫자가 하나 이상 있어야 합니다.";
        assertThat(validate("a@example.com", "plan-test-77", "!!")).isEqualTo(message);
        assertThat(validate("a@example.com", "plan-test-77", " ")).isEqualTo(message);
        assertThat(validate("a@example.com", "plan-test-77", "​​")).isEqualTo(message);
        assertThat(validate("a@example.com", "plan-test-77", "수수7")).isNull();
    }

}
