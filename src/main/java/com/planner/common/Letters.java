package com.planner.common;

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

    // 한글 채움 문자: U+3164 (ㅤ), U+115F, U+1160, U+FFA0
    private static boolean isHangulFiller(int codePoint) {
        return codePoint == 0x3164 || codePoint == 0x115F || codePoint == 0x1160 || codePoint == 0xFFA0;
    }

}
