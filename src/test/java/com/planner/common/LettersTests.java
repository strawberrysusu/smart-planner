package com.planner.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LettersTests {

    @Test
    void countsWhatPeopleSeeAsOneLetter() {
        assertThat(Letters.count("abc")).isEqualTo(3);
        assertThat(Letters.count("한글")).isEqualTo(2);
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
