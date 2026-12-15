package com.planner.auth;

import java.util.Locale;
import java.util.Set;

final class WeakPasswords {

    static final String REPEATED = "비밀번호가 너무 쉽습니다. 같은 글자나 짧은 묶음을 되풀이한 비밀번호(예: aaaaaaaa, 12121212)는 쓸 수 없습니다.";
    static final String SEQUENCE = "비밀번호가 너무 쉽습니다. 차례대로 이어지는 글자(예: 12345678, abcdefgh, 87654321, qwertyui)는 쓸 수 없습니다.";
    static final String COMMON = "비밀번호가 너무 쉽습니다. 많이 쓰는 비밀번호(예: password, qwer1234, iloveyou)나 거기에 숫자·기호만 붙인 것은 쓸 수 없습니다.";

    private static final int MAX_BLOCK = 4;

    private static final String[] SEQUENCES = {
            "0123456789".repeat(8),
            "abcdefghijklmnopqrstuvwxyz",
            "qwertyuiop", "asdfghjkl", "zxcvbnm",
            "가나다라마바사아자차카타파하",
            "ㄱㄴㄷㄹㅁㅂㅅㅇㅈㅊㅋㅌㅍㅎ" };

    private static final String[] REVERSED = new String[SEQUENCES.length];

    static {
        for (int i = 0; i < SEQUENCES.length; i++) {
            REVERSED[i] = new StringBuilder(SEQUENCES[i]).reverse().toString();
        }
    }

    private static final Set<String> COMMON_PASSWORDS = Set.of(
            "password", "passw0rd", "p@ssw0rd", "p@ssword", "pa$$word", "passwd", "pass", "iloveyou", "sunshine",
            "princess", "football", "baseball", "soccer", "welcome", "admin", "administrator", "root", "letmein",
            "monkey", "dragon", "master", "superman", "batman", "spiderman", "starwars", "trustno", "whatever",
            "computer", "internet", "login", "hello", "love", "test", "guest", "user", "secret", "changeme",
            "default", "shadow", "michael", "jordan", "killer", "freedom", "charlie", "hunter", "flower",
            "qwerty", "qwer", "asdf", "zxcv", "qazwsx", "1qaz2wsx", "zaq12wsx", "1qazxsw2", "1q2w3e", "1q2w3e4r",
            "1q2w3e4r5t", "q1w2e3r4", "q1w2e3r4t5", "qwe123", "123qwe", "1234qwer", "1234abcd", "a1b2c3d4", "abc",
            "abcd", "aa123456",
            "11223344", "1122334455", "12344321", "147258369", "741852963", "963852741",
            "samsung", "naver", "google", "kakao", "planner", "smartplanner", "스마트플래너",
            "dkssud", "dkssudgktpdy", "tkfkdgo", "tkfkdgody", "qlalfqjsgh", "비밀번호", "사랑해", "사랑해요",
            "안녕하세요", "가나다라");

    private static final String SYMBOLS = "!@#$%^&*()-_=+[]{};:'\",.<>/?`~|\\ ";

    private WeakPasswords() {
    }

    static String reason(String password) {
        String lower = password.toLowerCase(Locale.ROOT);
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

    private static boolean isRun(String text) {
        for (int i = 0; i < SEQUENCES.length; i++) {
            if (SEQUENCES[i].contains(text) || REVERSED[i].contains(text)) {
                return true;
            }
        }
        return false;
    }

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

    private static String dropFirst(String text) {
        return text.isEmpty() ? text : text.substring(text.offsetByCodePoints(0, 1));
    }

    private static String dropLast(String text) {
        return text.isEmpty() ? text : text.substring(0, text.offsetByCodePoints(text.length(), -1));
    }

}
