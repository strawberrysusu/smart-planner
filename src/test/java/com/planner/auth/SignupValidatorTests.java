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
