package com.planner.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

// 글자 수 세기와 "글자가 있는지" 검사만 확인한다. 스프링도 DB도 쓰지 않는다
class LettersTests {

    @Test
    void countsWhatPeopleSeeAsOneLetter() {
        assertThat(Letters.count("abc")).isEqualTo(3);
        assertThat(Letters.count("한글")).isEqualTo(2);
        // 자바의 length() 로는 2 이지만 한 글자다
        assertThat("😀".length()).isEqualTo(2);
        assertThat(Letters.count("😀")).isEqualTo(1);
        assertThat(Letters.count("𠮷")).isEqualTo(1);
        assertThat(Letters.count("")).isZero();
    }

    @Test
    void hangulFillersAndSymbolsAreNotLetters() {
        assertThat(Letters.hasLetterOrDigit("ㅤ")).isFalse();
        assertThat(Letters.hasLetterOrDigit("ᅟᅠﾠ")).isFalse();
        assertThat(Letters.hasLetterOrDigit("!!😀")).isFalse();
        assertThat(Letters.hasLetterOrDigit("𠮷")).isTrue();
        assertThat(Letters.hasLetterOrDigit("7")).isTrue();
        assertThat(Letters.hasLetterOrDigit("ㅤ가")).isTrue();
    }

}
