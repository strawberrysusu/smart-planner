package com.planner.common;

import java.text.Normalizer;

// 글자 수를 세고, 글자가 들어 있는지 보는 도구. 가입, 설정, 라벨, 팀, 일정이 같이 쓴다.
//
// 자바의 String.length() 는 "사람이 보는 글자 수"가 아니다. 이모지나 아주 드문 한자(예: 𠮷)는 한 글자인데 2로 센다.
// 그래서 length() 로 세면 이모지 4개 비밀번호가 "8자 이상"을 통과하고, 𠮷 한 글자 닉네임은 글자가 아닌 것으로 본다.
// 여기서는 유니코드 한 글자(코드 포인트)를 1로 센다. MySQL 이 VARCHAR(20) 의 "20자"를 세는 방법과 같다
public final class Letters {

    private Letters() {
    }

    // 글자 수 (이모지, 드문 한자도 한 글자)
    public static int count(String text) {
        return text.codePointCount(0, text.length());
    }

    // 글자(한글, 영문, 한자 등)나 숫자가 하나라도 있으면 true.
    // 한글 채움 문자(ㅤ 같은 것)는 글자로 분류되지만 화면에는 빈칸처럼 보여서, 이것만으로 된 닉네임을 막으려고 글자로 치지 않는다
    public static boolean hasLetterOrDigit(String text) {
        return text.codePoints().anyMatch(c -> Character.isLetterOrDigit(c) && !isHangulFiller(c));
    }

    // 화면에 보이는 글자가 하나라도 있으면 true. 팀 이름, 라벨 이름, 일정 제목이 쓴다 (독립 리뷰 E5).
    // 닉네임 규칙(hasLetterOrDigit)과 같은 생각인데, 기호와 이모지(☕, 🍺)도 보이는 글자로 친다 (라벨·제목은 이모지 하나여도 된다).
    // 빈칸(전각 빈칸 포함), 보이지 않는 글자(폭 없는 빈칸 U+200B 등), 혼자 붙는 점·획, 한글 채움 문자는 보이는 글자가 아니다
    public static boolean hasVisible(String text) {
        return text.codePoints().anyMatch(c -> !Character.isWhitespace(c) && !Character.isSpaceChar(c)
                && !isInvisibleType(Character.getType(c)) && !isHangulFiller(c) && c != 0x2800);
    }

    // 사람이 입력한 이름·제목을 저장하기 좋게 다듬는다.
    // 1. 한글 자모가 따로 떨어져 온 것(맥의 파일 이름에서 복사한 글자 등)을 보통 한글로 합친다 (NFC)
    // 2. 보이지 않는 서식 글자(폭 없는 빈칸 U+200B 등)를 뺀다. 단, 이모지를 잇는 U+200D 는 남긴다
    // 3. 앞뒤 빈칸(전각 빈칸 포함)을 뗀다
    // MySQL 은 이런 글자를 빼고 비교해서 "휴가"와 "휴가 + U+200B"를 같은 이름으로 보는데 자바는 다르게 봐서,
    // 상황 바꾸기의 기본 라벨 더하기가 500 으로 끝났다 (독립 리뷰 B6·E4). 저장하기 전에 다듬어서 둘이 같게 본다
    public static String clean(String text) {
        String composed = Normalizer.normalize(text, Normalizer.Form.NFC);
        StringBuilder kept = new StringBuilder();
        composed.codePoints()
                .filter(c -> Character.getType(c) != Character.FORMAT || c == 0x200D)
                .forEach(kept::appendCodePoint);
        return kept.toString().strip();
    }

    private static boolean isInvisibleType(int type) {
        return type == Character.FORMAT || type == Character.CONTROL || type == Character.NON_SPACING_MARK
                || type == Character.ENCLOSING_MARK || type == Character.UNASSIGNED || type == Character.SURROGATE;
    }

    // 한글 채움 문자: U+3164 (ㅤ), U+115F, U+1160, U+FFA0
    private static boolean isHangulFiller(int codePoint) {
        return codePoint == 0x3164 || codePoint == 0x115F || codePoint == 0x1160 || codePoint == 0xFFA0;
    }

}
