package com.planner.auth;

import java.util.Locale;
import java.util.Set;

// 너무 쉬운 비밀번호를 알아보는 곳. 가입과 비밀번호 바꾸기가 SignupValidator.passwordError 를 거쳐 같이 쓴다.
// 예전에는 길이(8자 이상)만 봐서 12345678, aaaaaaaa, password1 도 통과했다. 그러면 이메일을 아는 사람이
// 흔한 비밀번호 몇 개만 넣어 봐도 들어올 수 있다 (독립 리뷰 D9). 그래서 세 가지를 더 막는다.
// 1. 같은 글자나 4글자까지의 짧은 묶음을 되풀이한 것: aaaaaaaa, 12121212, abcabcab, qwerqwer
// 2. 차례대로 이어지는 글자 (앞으로든 거꾸로든): 12345678, 87654321, 1234567890, abcdefgh, qwertyui(키보드 한 줄), 가나다라마바사아
// 3. 많이 쓰는 비밀번호, 그리고 그 뒤에 숫자·기호만 붙인 것: password, Password1!, qwer1234, iloveyou2
// 1·2는 앞이나 뒤에 한 글자만 덧붙인 것도 막는다 (a1234567, 12345678!, aaaaaaa1).
// 대소문자는 구별하지 않는다 (PASSWORD 도 password 로 본다). 이미 가입한 사람의 비밀번호는 로그인 때 검사하지 않는다
final class WeakPasswords {

    static final String REPEATED = "비밀번호가 너무 쉽습니다. 같은 글자나 짧은 묶음을 되풀이한 비밀번호(예: aaaaaaaa, 12121212)는 쓸 수 없습니다.";
    static final String SEQUENCE = "비밀번호가 너무 쉽습니다. 차례대로 이어지는 글자(예: 12345678, abcdefgh, 87654321, qwertyui)는 쓸 수 없습니다.";
    static final String COMMON = "비밀번호가 너무 쉽습니다. 많이 쓰는 비밀번호(예: password, qwer1234, iloveyou)나 거기에 숫자·기호만 붙인 것은 쓸 수 없습니다.";

    // 되풀이로 보는 묶음의 가장 긴 길이 (abcdabcd 까지)
    private static final int MAX_BLOCK = 4;

    // 차례대로 이어지는 글자의 줄. 비밀번호가 이 줄의 연속된 한 부분(또는 거꾸로 읽은 한 부분)과 같으면 "차례대로"다.
    // 숫자는 9 다음에 0 이 와도 이어진 것으로 본다 (1234567890, 78901234). 그래서 숫자 줄은 여러 번 이어 붙였다 (72자까지 덮는다)
    private static final String[] SEQUENCES = {
            "0123456789".repeat(8),
            "abcdefghijklmnopqrstuvwxyz",
            // 키보드의 글자 줄
            "qwertyuiop", "asdfghjkl", "zxcvbnm",
            // 한글 차례 (가나다라..., ㄱㄴㄷㄹ...)
            "가나다라마바사아자차카타파하",
            "ㄱㄴㄷㄹㅁㅂㅅㅇㅈㅊㅋㅌㅍㅎ" };

    // 위 줄들을 거꾸로 읽은 것 (87654321, hgfedcba, poiuytre ...)
    private static final String[] REVERSED = new String[SEQUENCES.length];

    static {
        for (int i = 0; i < SEQUENCES.length; i++) {
            REVERSED[i] = new StringBuilder(SEQUENCES[i]).reverse().toString();
        }
    }

    // 많이 쓰는 비밀번호 (소문자). 비밀번호 끝의 숫자·기호를 뗀 것과도 비교하므로 password1, Password!, qwer1234, iloveyou2 도 걸린다.
    // 세계에서 가장 많이 쓰인다는 비밀번호 목록들의 윗부분과, 한국에서 많이 쓰는 것(키보드 배열, 한글 자판으로 친 "안녕하세요" 등),
    // 이 사이트의 이름에서 골랐다. 8자가 안 되는 말(pass, love)도 넣은 까닭은 뒤에 숫자를 붙이면 8자가 되기 때문이다 (love1234)
    private static final Set<String> COMMON_PASSWORDS = Set.of(
            // 영어 단어와 그 변형
            "password", "passw0rd", "p@ssw0rd", "p@ssword", "pa$$word", "passwd", "pass", "iloveyou", "sunshine",
            "princess", "football", "baseball", "soccer", "welcome", "admin", "administrator", "root", "letmein",
            "monkey", "dragon", "master", "superman", "batman", "spiderman", "starwars", "trustno", "whatever",
            "computer", "internet", "login", "hello", "love", "test", "guest", "user", "secret", "changeme",
            "default", "shadow", "michael", "jordan", "killer", "freedom", "charlie", "hunter", "flower",
            // 키보드 배열 (한국에서 특히 많이 쓴다)
            "qwerty", "qwer", "asdf", "zxcv", "qazwsx", "1qaz2wsx", "zaq12wsx", "1qazxsw2", "1q2w3e", "1q2w3e4r",
            "1q2w3e4r5t", "q1w2e3r4", "q1w2e3r4t5", "qwe123", "123qwe", "1234qwer", "1234abcd", "a1b2c3d4", "abc",
            "abcd", "aa123456",
            // 숫자 모양
            "11223344", "1122334455", "12344321", "147258369", "741852963", "963852741",
            // 회사·사이트 이름
            "samsung", "naver", "google", "kakao", "planner", "smartplanner", "스마트플래너",
            // 한글 자판으로 친 한국어 (안녕, 안녕하세요, 사랑해, 사랑해요, 비밀번호)와 한국어 그대로
            "dkssud", "dkssudgktpdy", "tkfkdgo", "tkfkdgody", "qlalfqjsgh", "비밀번호", "사랑해", "사랑해요",
            "안녕하세요", "가나다라");

    // 끝에서 떼어 내는 기호 (숫자와 함께)
    private static final String SYMBOLS = "!@#$%^&*()-_=+[]{};:'\",.<>/?`~|\\ ";

    private WeakPasswords() {
    }

    // 쉬운 비밀번호면 화면에 보여 줄 까닭 문장, 아니면 null. 길이 검사는 부르는 쪽(SignupValidator)이 먼저 한다
    static String reason(String password) {
        String lower = password.toLowerCase(Locale.ROOT);
        // 그대로, 앞의 한 글자를 뗀 것, 뒤의 한 글자를 뗀 것
        String[] cores = { lower, dropFirst(lower), dropLast(lower) };
        for (String core : cores) {
            if (repeatsShortBlock(core)) {
                return REPEATED;
            }
        }
        for (String core : cores) {
            if (isRun(core)) {
                return SEQUENCE;
            }
        }
        if (COMMON_PASSWORDS.contains(lower) || COMMON_PASSWORDS.contains(withoutTrailingDigitsAndSymbols(lower))) {
            return COMMON;
        }
        return null;
    }

    // 4글자까지의 묶음이 처음부터 끝까지 되풀이되는지 (묶음이 두 번 이상 들어 있을 때만). 예: aaaa, 1212, abcabca
    private static boolean repeatsShortBlock(String text) {
        int[] letters = text.codePoints().toArray();
        for (int block = 1; block <= MAX_BLOCK; block++) {
            if (letters.length < block * 2) {
                break;
            }
            boolean same = true;
            for (int i = block; i < letters.length && same; i++) {
                same = letters[i] == letters[i - block];
            }
            if (same) {
                return true;
            }
        }
        return false;
    }

    // 차례대로 이어지는 글자의 줄(앞으로든 거꾸로든) 안에 통째로 들어 있는지
    private static boolean isRun(String text) {
        for (int i = 0; i < SEQUENCES.length; i++) {
            if (SEQUENCES[i].contains(text) || REVERSED[i].contains(text)) {
                return true;
            }
        }
        return false;
    }

    // 끝의 숫자와 기호를 뗀 것. "password123!" -> "password", "12345678" -> ""
    private static String withoutTrailingDigitsAndSymbols(String text) {
        int end = text.length();
        while (end > 0) {
            char last = text.charAt(end - 1);
            if ((last >= '0' && last <= '9') || SYMBOLS.indexOf(last) >= 0) {
                end--;
            } else {
                break;
            }
        }
        return text.substring(0, end);
    }

    // 앞의 한 글자(이모지처럼 두 칸을 쓰는 글자도 한 글자)를 뗀 것
    private static String dropFirst(String text) {
        return text.isEmpty() ? text : text.substring(text.offsetByCodePoints(0, 1));
    }

    // 뒤의 한 글자를 뗀 것
    private static String dropLast(String text) {
        return text.isEmpty() ? text : text.substring(0, text.offsetByCodePoints(text.length(), -1));
    }

}
