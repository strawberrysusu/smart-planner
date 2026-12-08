package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

// 가입 규칙만 확인한다. 스프링도 DB도 쓰지 않는 가장 가벼운 테스트다
class SignupValidatorTests {

    private static String validate(String email, String password, String nickname) {
        return SignupValidator.validate(new SignupRequest(email, password, nickname));
    }

    @Test
    void acceptsNormalInput() {
        assertThat(validate("a@example.com", "password1", "수수")).isNull();
        assertThat(validate("  A@Example.com  ", "password1", "  수수  ")).isNull();
    }

    @Test
    void rejectsMissingValues() {
        assertThat(SignupValidator.validate(null)).isEqualTo("입력값을 확인해 주세요.");
        assertThat(validate(null, "password1", "수수")).isEqualTo("입력값을 확인해 주세요.");
        assertThat(validate("a@example.com", null, "수수")).isEqualTo("입력값을 확인해 주세요.");
        assertThat(validate("a@example.com", "password1", null)).isEqualTo("입력값을 확인해 주세요.");
        assertThat(validate("a@example.com", "password1", "   ")).isEqualTo("입력값을 확인해 주세요.");
        assertThat(validate("a@example.com", "        ", "수수")).isEqualTo("입력값을 확인해 주세요.");
    }

    @Test
    void rejectsBadEmail() {
        String message = "이메일 형식이 올바르지 않습니다.";
        assertThat(validate("no-at-sign.com", "password1", "수수")).isEqualTo(message);
        assertThat(validate("@example.com", "password1", "수수")).isEqualTo(message);
        assertThat(validate("a@b@example.com", "password1", "수수")).isEqualTo(message);
        assertThat(validate("a@nodot", "password1", "수수")).isEqualTo(message);
        assertThat(validate("a@.com", "password1", "수수")).isEqualTo(message);
        assertThat(validate("a@example.", "password1", "수수")).isEqualTo(message);
        assertThat(validate("a b@example.com", "password1", "수수")).isEqualTo(message);
        assertThat(validate("한글@example.com", "password1", "수수")).isEqualTo(message);
        // 눈에 보이지 않는 문자(폭 없는 공백)가 낀 이메일
        assertThat(validate("a​@example.com", "password1", "수수")).isEqualTo(message);
    }

    // Codex 11번: 이런 주소로도 가입이 됐다
    @Test
    void rejectsBrokenDomainsAndLocalParts() {
        String message = "이메일 형식이 올바르지 않습니다.";
        String[] bad = {
                "a@b..com", "a@.example.com", "a@b/.com", "a@-example.com", "a@example-.com", "a@example.c",
                "a@example.123", ".a@example.com", "a.@example.com", "a..b@example.com", "a@example..",
                "a@@example.com", "a@exam_ple.com", "a!b@example.com", "a@" + "x".repeat(64) + ".com" };
        for (String email : bad) {
            assertThat(validate(email, "password1", "수수")).as(email).isEqualTo(message);
        }
    }

    @Test
    void acceptsUsualAddresses() {
        String[] good = { "first.last+tag@sub.example.co.kr", "a_b%c-d@ex-ample.com", "A@Example.COM", "a1@b2.io" };
        for (String email : good) {
            assertThat(validate(email, "password1", "수수")).as(email).isNull();
        }
    }

    @Test
    void rejectsTooLongEmail() {
        String email = "a".repeat(89) + "@example.com"; // 101자
        assertThat(email).hasSize(101);
        assertThat(validate(email, "password1", "수수")).isEqualTo("이메일은 100자 이하여야 합니다.");
    }

    @Test
    void rejectsShortPassword() {
        assertThat(validate("a@example.com", "1234567", "수수")).isEqualTo("비밀번호는 8자 이상이어야 합니다.");
    }

    @Test
    void rejectsPasswordLongerThan72Bytes() {
        String message = "비밀번호가 너무 깁니다. (영문 72자, 한글 24자 이하)";
        assertThat(validate("a@example.com", "a".repeat(72), "수수")).isNull();
        assertThat(validate("a@example.com", "a".repeat(73), "수수")).isEqualTo(message);
        assertThat(validate("a@example.com", "가".repeat(24), "수수")).isNull();
        assertThat(validate("a@example.com", "가".repeat(25), "수수")).isEqualTo(message);
    }

    @Test
    void rejectsLongNickname() {
        assertThat(validate("a@example.com", "password1", "가".repeat(20))).isNull();
        assertThat(validate("a@example.com", "password1", "가".repeat(21))).isEqualTo("닉네임은 1~20자로 입력해 주세요.");
    }

    // Codex 16번: 글자 수를 사람이 보는 글자로 센다 (이모지·드문 한자도 한 글자)
    @Test
    void countsLettersAsPeopleSeeThem() {
        // 이모지 4개는 4자라서 "8자 이상"이 아니다. 8개는 8자 (32바이트라 72바이트 안)
        assertThat(validate("a@example.com", "😀".repeat(4), "수수")).isEqualTo("비밀번호는 8자 이상이어야 합니다.");
        assertThat(validate("a@example.com", "😀".repeat(8), "수수")).isNull();
        // 드문 한자 𠮷 하나도 글자다
        assertThat(validate("a@example.com", "password1", "𠮷")).isNull();
        // 닉네임 20자는 이모지로 세어도 20자
        assertThat(validate("a@example.com", "password1", "가" + "😀".repeat(19))).isNull();
        assertThat(validate("a@example.com", "password1", "가" + "😀".repeat(20))).isEqualTo("닉네임은 1~20자로 입력해 주세요.");
    }

    @Test
    void hangulFillerIsNotALetter() {
        String message = "닉네임에는 글자나 숫자가 하나 이상 있어야 합니다.";
        // 한글 채움 문자는 화면에 빈칸처럼 보인다
        for (String filler : new String[] { "ㅤ", "ᅟ", "ᅠ", "ﾠ", "ㅤㅤ" }) {
            assertThat(validate("a@example.com", "password1", filler)).as(filler).isEqualTo(message);
        }
        assertThat(validate("a@example.com", "password1", "ㅤ수수")).isNull();
    }

    @Test
    void rejectsNicknameWithoutLetterOrDigit() {
        String message = "닉네임에는 글자나 숫자가 하나 이상 있어야 합니다.";
        assertThat(validate("a@example.com", "password1", "!!")).isEqualTo(message);
        // 눈에 보이지 않는 문자만 있는 닉네임 (줄바꿈 없는 공백, 폭 없는 공백)
        assertThat(validate("a@example.com", "password1", " ")).isEqualTo(message);
        assertThat(validate("a@example.com", "password1", "​​")).isEqualTo(message);
        assertThat(validate("a@example.com", "password1", "수수7")).isNull();
    }

}
