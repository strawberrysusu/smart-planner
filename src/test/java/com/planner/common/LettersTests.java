// ====================================================================================
// 이 파일 한눈에 보기: LettersTests.java
// ====================================================================================
// [한마디로]
// Letters(글자 수를 세고 글자가 있는지 보는 도구)가 약속대로 세는지 확인하는 테스트예요.
// 식당으로 치면, 주문서의 이름 칸을 재는 자가 눈금대로 재는지 미리 점검하는 거예요.
//
// [이 파일이 확인하는 것]
// - 사람이 보는 글자 하나(이모지, 드문 한자 포함)를 1로 세요.
// - 한글 채움 문자(빈칸처럼 보이는 글자)와 기호만 있으면 "글자 없음"으로 봐요.
//
// [테스트 하나를 읽는 법]
// 이 파일은 준비할 것이 없어요. 도구에 글자를 넣어 보고(실행), 결과가 약속과 같은지 봐요(확인).
// 스프링도 DB 도 켜지 않아서 아주 빨리 끝나요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → Letters.java (확인 대상)
//
// [이 파일에 나오는 낯선 말]
// - assertThat(...).isEqualTo(...): "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패(빨간색)해요.
// - length(): 자바가 글자 수라고 알려 주는 값이에요. 이모지 하나를 2로 세는 약점이 있어요.
// - 한글 채움 문자: 글자로 분류되지만 화면에는 빈칸처럼 보이는 글자예요. (ㅤ 같은 것)
// ====================================================================================

// 이 파일은 common 폴더(패키지)에 있어요.
// common 은 여러 기능이 함께 쓰는 도구를 모아 둔 곳이고, 이 파일은 그 도구를 확인해요.
package com.planner.common;

// [가져오기(import)]
// - assertThat: "결과가 이래야 한다"고 확인할 때 쓰는 도구예요 (AssertJ 라는 도구 모음)
// - Test: "이 메서드는 테스트"라는 이름표 @Test 를 가져와요 (JUnit)
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

// LettersTests 는 글자 수 세기와 "글자가 있는지" 검사만 확인하는 테스트 클래스예요.
// 스프링도 DB 도 쓰지 않아요.
class LettersTests {

    // ------------------------------------------------------------------------------
    // 테스트: 사람이 한 글자로 보는 것은 1로 센다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 영문, 한글, 이모지, 드문 한자(𠮷)를 모두 "보이는 글자 하나 = 1"로 세요.
    // [왜 이 테스트가 있나요] 자바의 length() 로 세면 이모지가 2가 돼서, 이모지 4개로 "8자 이상"
    // 비밀번호 규칙을 통과하는 일이 생겨요. MySQL 이 "20자"를 세는 방법과 맞춰 둔 약속이에요.
    // [따라가 보기] "abc" 는 3, "한글" 은 2, 이모지 하나는 1, "𠮷" 은 1, 빈 글자는 0 이에요.
    @Test
    void countsWhatPeopleSeeAsOneLetter() {
        // Letters.count 에 글자를 넣고, 돌아온 글자 수가 기대한 값과 같은지 확인해요.
        assertThat(Letters.count("abc")).isEqualTo(3);
        assertThat(Letters.count("한글")).isEqualTo(2);
        // 비교를 위해 자바의 length() 를 보여 줘요. 이모지 하나가 2로 세어져요. (그래서 count 가 따로 있어요)
        assertThat("😀".length()).isEqualTo(2);
        assertThat(Letters.count("😀")).isEqualTo(1);
        // 드문 한자 "𠮷"(요시)도 length() 로는 2 지만 한 글자라서 1 이에요. 빈 글자는 isZero(0 이어야 함)예요.
        assertThat(Letters.count("𠮷")).isEqualTo(1);
        assertThat(Letters.count("")).isZero();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 한글 채움 문자와 기호만 있으면 글자로 치지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] hasLetterOrDigit 은 글자(한글, 영문, 한자 등)나 숫자가 하나라도 있어야 true 예요.
    // 한글 채움 문자, 느낌표, 이모지만 있으면 false 예요.
    // [왜 이 테스트가 있나요] 한글 채움 문자는 글자로 분류되지만 화면에는 빈칸처럼 보여요.
    // 이것만으로 이루어진 닉네임이 통과하면 "이름 없는 회원"이 생겨요.
    // [따라가 보기] 채움 문자만 → false, "!!😀" → false, "𠮷" → true, "7" → true,
    // 채움 문자 뒤에 "가"가 붙으면 → true 예요.
    @Test
    void hangulFillersAndSymbolsAreNotLetters() {
        // 한글 채움 문자 하나만 있으면 false(글자 없음)예요. (isFalse 는 "거짓이어야 한다"는 확인이에요)
        assertThat(Letters.hasLetterOrDigit("ㅤ")).isFalse();
        assertThat(Letters.hasLetterOrDigit("ᅟᅠﾠ")).isFalse();
        assertThat(Letters.hasLetterOrDigit("!!😀")).isFalse();
        // 드문 한자 하나, 숫자 하나는 글자로 쳐서 true 예요. 채움 문자 뒤에 진짜 글자가 있어도 true 예요.
        assertThat(Letters.hasLetterOrDigit("𠮷")).isTrue();
        assertThat(Letters.hasLetterOrDigit("7")).isTrue();
        assertThat(Letters.hasLetterOrDigit("ㅤ가")).isTrue();
    }

}
