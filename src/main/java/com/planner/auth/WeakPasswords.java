// ====================================================================================
// 이 파일 한눈에 보기: WeakPasswords.java
// ====================================================================================
// [한마디로]
// 너무 쉬운 비밀번호(12345678, aaaaaaaa, password1 같은 것)를 알아보는 곳이에요.
// 식당으로 치면 "이 열쇠는 누구나 따라 만들 수 있으니 안 됩니다"라고 돌려보내는 검사원이에요.
//
// [왜 필요한가요]
// 길이만 보면 12345678 도 통과해요. 그러면 이메일을 아는 사람이 흔한 비밀번호 몇 개만 넣어 봐도
// 남의 계정에 들어올 수 있어요 (독립 리뷰 D9).
//
// [사이트에서 언제 실행되나요]
// 가입할 때와 설정에서 비밀번호를 바꿀 때, SignupValidator 의 passwordError 가 길이 검사 뒤에 불러요.
// 이미 가입한 사람의 비밀번호는 로그인 때 검사하지 않아요.
//
// [앞뒤로 이어지는 파일]
// SignupValidator(passwordError) → 이 파일의 reason 메서드. 이 파일은 다른 우리 파일을 부르지 않아요.
//
// [이 파일에 나오는 낯선 말]
// - 상수(static final): 한 번 정하면 바꿀 수 없는 값이에요. 이름을 대문자로 써요.
// - Set: 같은 값이 겹치지 않게 담는 상자예요. "이 값이 들어 있나?"를 빠르게 확인해요.
// - 배열(String[]): 글자를 번호 순서대로 늘어놓은 목록이에요. 번호는 0 부터 세요.
// - 코드 포인트: 유니코드(세상의 모든 글자에 번호를 붙인 목록)에서 글자 하나에 붙은 번호예요.
//   이모지도 한 글자로 세려고 써요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인처럼 회원 확인과 관련된 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// - Locale: 나라와 언어를 나타내는 자바 기본 도구. 소문자로 바꿀 때 나라마다 다른 규칙에 흔들리지 않게 써요
// - Set: 같은 값이 겹치지 않게 담는 상자 (자바 기본 도구)
import java.util.Locale;
import java.util.Set;

// 너무 쉬운 비밀번호를 알아보는 곳이에요. 가입과 비밀번호 바꾸기가 SignupValidator.passwordError 를 거쳐 같이 써요.
// 예전에는 길이(8자 이상)만 봐서 12345678, aaaaaaaa, password1 도 통과했어요. 그러면 이메일을 아는 사람이
// 흔한 비밀번호 몇 개만 넣어 봐도 들어올 수 있어요 (독립 리뷰 D9). 그래서 세 가지를 더 막아요.
// 1. 같은 글자나 4글자까지의 짧은 묶음을 되풀이한 것: aaaaaaaa, 12121212, abcabcab, qwerqwer
// 2. 차례대로 이어지는 글자 (앞으로든 거꾸로든): 12345678, 87654321, 1234567890, abcdefgh,
//    qwertyui(키보드 한 줄), 가나다라마바사아
// 3. 많이 쓰는 비밀번호, 그리고 그 뒤에 숫자·기호만 붙인 것: password, Password1!, qwer1234, iloveyou2
// 1·2는 앞이나 뒤에 한 글자만 덧붙인 것도 막아요 (a1234567, 12345678!, aaaaaaa1).
// 대소문자는 구별하지 않아요 (PASSWORD 도 password 로 봐요). 이미 가입한 사람의 비밀번호는 로그인 때
// 검사하지 않아요.
//
// (문법) final class 는 "이 클래스를 물려받을 수 없다"는 뜻이에요. 앞에 public 이 없으면
// 같은 폴더(auth) 안의 파일만 쓸 수 있어요. 안의 메서드는 모두 static 이라 객체 없이 불러요.
final class WeakPasswords {

    // 걸렸을 때 화면에 보여 줄 안내 문장 세 가지예요. 어떤 이유로 걸렸는지에 따라 하나가 나가요.
    // (문법) static final String 은 바뀌지 않는 글자 값이에요. 테스트 코드도 가져다 쓸 수 있게
    // public 도 private 도 붙이지 않았어요.
    static final String REPEATED = "비밀번호가 너무 쉽습니다. 같은 글자나 짧은 묶음을 되풀이한 비밀번호(예: aaaaaaaa, 12121212)는 쓸 수 없습니다.";
    static final String SEQUENCE = "비밀번호가 너무 쉽습니다. 차례대로 이어지는 글자(예: 12345678, abcdefgh, 87654321, qwertyui)는 쓸 수 없습니다.";
    static final String COMMON = "비밀번호가 너무 쉽습니다. 많이 쓰는 비밀번호(예: password, qwer1234, iloveyou)나 거기에 숫자·기호만 붙인 것은 쓸 수 없습니다.";

    // 되풀이로 보는 묶음의 가장 긴 길이예요 (abcdabcd 까지). 5글자 묶음부터는 보지 않아요.
    private static final int MAX_BLOCK = 4;

    // 차례대로 이어지는 글자의 줄이에요. 비밀번호가 이 줄의 연속된 한 부분(또는 거꾸로 읽은 한 부분)과
    // 같으면 "차례대로"예요.
    // 숫자는 9 다음에 0 이 와도 이어진 것으로 봐요 (1234567890, 78901234). 그래서 숫자 줄은 여러 번
    // 이어 붙였어요 (72자까지 덮어요). repeat(8) 은 앞의 글자를 8번 되풀이해 붙이라는 뜻이에요.
    private static final String[] SEQUENCES = {
            "0123456789".repeat(8),
            "abcdefghijklmnopqrstuvwxyz",
            // 키보드의 글자 줄 (영문 자판의 위, 가운데, 아래 줄)
            "qwertyuiop", "asdfghjkl", "zxcvbnm",
            // 한글 차례 (가나다라..., ㄱㄴㄷㄹ...)
            "가나다라마바사아자차카타파하",
            "ㄱㄴㄷㄹㅁㅂㅅㅇㅈㅊㅋㅌㅍㅎ" };

    // 위 줄들을 거꾸로 읽은 것이에요 (87654321, hgfedcba, poiuytre ...).
    // 같은 개수만큼 빈 칸을 가진 배열을 먼저 만들고, 아래 static 블록에서 채워요.
    private static final String[] REVERSED = new String[SEQUENCES.length];

    // (문법) static { ... } 는 이 클래스를 처음 쓸 때 딱 한 번 실행되는 준비 코드예요.
    // 위 줄을 하나씩 꺼내 StringBuilder(글자를 이어 붙이고 뒤집는 도구)로 거꾸로 뒤집어 REVERSED 에 넣어요.
    static {
        for (int i = 0; i < SEQUENCES.length; i++) {
            REVERSED[i] = new StringBuilder(SEQUENCES[i]).reverse().toString();
        }
    }

    // 많이 쓰는 비밀번호예요 (소문자). 비밀번호 끝의 숫자·기호를 뗀 것과도 비교하므로
    // password1, Password!, qwer1234, iloveyou2 도 걸려요.
    // 세계에서 가장 많이 쓰인다는 비밀번호 목록들의 윗부분과, 한국에서 많이 쓰는 것(키보드 배열,
    // 한글 자판으로 친 "안녕하세요" 등), 이 사이트의 이름에서 골랐어요.
    // 8자가 안 되는 말(pass, love)도 넣은 까닭은 뒤에 숫자를 붙이면 8자가 되기 때문이에요 (love1234).
    private static final Set<String> COMMON_PASSWORDS = Set.of(
            // 영어 단어와 그 변형
            "password", "passw0rd", "p@ssw0rd", "p@ssword", "pa$$word", "passwd", "pass", "iloveyou", "sunshine",
            "princess", "football", "baseball", "soccer", "welcome", "admin", "administrator", "root", "letmein",
            // 이름, 영화, 흔한 단어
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

    // 비밀번호 끝에서 숫자와 함께 떼어 내는 기호들이에요. 아래 withoutTrailingDigitsAndSymbols 가 써요.
    private static final String SYMBOLS = "!@#$%^&*()-_=+[]{};:'\",.<>/?`~|\\ ";

    // 생성자를 private 으로 막아 두었어요. 도구 모음이라 객체를 만들 일이 없어요.
    private WeakPasswords() {
    }

    // ------------------------------------------------------------------------------
    // reason: 쉬운 비밀번호인지 판단하기
    // ------------------------------------------------------------------------------
    // [하는 일] 위의 세 가지 이유 중 하나에 걸리는지 차례로 봐요.
    // [언제 불리나요] SignupValidator 의 passwordError 가 길이 검사를 마친 뒤에 불러요.
    //   길이 검사는 부르는 쪽(SignupValidator)이 먼저 해요.
    // [받는 것] password = 손님이 적은 비밀번호
    // [돌려주는 것] 쉬운 비밀번호면 화면에 보여 줄 까닭 문장, 아니면 null
    // [예로 따라가 보기]
    //   비밀번호가 "a1234567" 이라면
    //   1) 되풀이 검사는 그대로, 앞 한 글자를 뗀 "1234567", 뒤 한 글자를 뗀 "a123456" 모두 통과해요.
    //   2) 차례 검사에서 앞 한 글자를 뗀 "1234567" 이 숫자 줄 안에 들어 있어서 걸려요.
    //   3) SEQUENCE 문장이 돌아가고, 호출한 쪽이 그것을 화면에 보여 줘요.
    static String reason(String password) {
        // 1단계. 대소문자 구별을 없애려고 모두 소문자로 바꿔요.
        String lower = password.toLowerCase(Locale.ROOT);
        // 2단계. 검사할 후보 세 개: 그대로, 앞의 한 글자를 뗀 것, 뒤의 한 글자를 뗀 것.
        // 한 글자 덧붙인 비밀번호(a1234567)도 잡으려는 거예요.
        // (문법) { 가, 나, 다 } 는 값을 늘어놓아 배열을 만드는 모양이에요.
        String[] cores = { lower, dropFirst(lower), dropLast(lower) };
        // 3단계. 후보마다 되풀이 검사. 하나라도 걸리면 바로 이유를 돌려줘요.
        for (String core : cores) {
            if (repeatsShortBlock(core)) {
                return REPEATED;
            }
        }
        // 4단계. 같은 방식으로 차례대로 이어지는 글자인지 검사해요.
        for (String core : cores) {
            if (isRun(core)) {
                return SEQUENCE;
            }
        }
        // 5단계. 많이 쓰는 비밀번호 목록에 있는지 봐요. 그대로와, 끝의 숫자·기호를 뗀 것 둘 다 봐요.
        if (COMMON_PASSWORDS.contains(lower) || COMMON_PASSWORDS.contains(withoutTrailingDigitsAndSymbols(lower))) {
            return COMMON;
        }
        // 어디에도 걸리지 않았으니 괜찮은 비밀번호예요. null 은 "문제 없음"이라는 뜻이에요.
        return null;
    }

    // 4글자까지의 묶음이 처음부터 끝까지 되풀이되는지 봐요 (묶음이 두 번 이상 들어 있을 때만).
    // 예: aaaa, 1212, abcabca
    private static boolean repeatsShortBlock(String text) {
        // 글자를 하나씩 번호(코드 포인트)로 바꿔 배열에 담아요. 이모지도 한 칸이 돼요.
        int[] letters = text.codePoints().toArray();
        // 묶음 길이를 1, 2, 3, 4 로 바꿔 가며 확인해요.
        for (int block = 1; block <= MAX_BLOCK; block++) {
            // 묶음이 두 번 들어갈 만큼 길지 않으면 더 볼 필요가 없어요.
            if (letters.length < block * 2) {
                break;
            }
            // block 칸 앞의 글자와 계속 같으면 묶음이 되풀이되는 거예요. 한 번이라도 다르면 멈춰요.
            boolean same = true;
            for (int i = block; i < letters.length && same; i++) {
                same = letters[i] == letters[i - block];
            }
            // 끝까지 같았다면 되풀이가 맞아요.
            if (same) {
                return true;
            }
        }
        // 어떤 묶음 길이로도 되풀이가 아니었어요.
        return false;
    }

    // 차례대로 이어지는 글자의 줄(앞으로든 거꾸로든) 안에 통째로 들어 있는지 봐요.
    // 예: "3456" 은 숫자 줄 "0123456789..." 안에 그대로 들어 있어서 true 예요.
    private static boolean isRun(String text) {
        for (int i = 0; i < SEQUENCES.length; i++) {
            if (SEQUENCES[i].contains(text) || REVERSED[i].contains(text)) {
                return true;
            }
        }
        return false;
    }

    // 끝의 숫자와 기호를 뗀 것이에요. "password123!" -> "password", "12345678" -> ""
    private static String withoutTrailingDigitsAndSymbols(String text) {
        // 끝에서부터 한 칸씩 앞으로 오면서, 숫자나 기호인 동안 end 를 줄여요. 글자를 만나면 멈춰요.
        int end = text.length();
        while (end > 0) {
            // 맨 끝 글자 하나를 꺼내요. charAt(번호)는 그 자리의 글자를 알려 줘요.
            char last = text.charAt(end - 1);
            // 0~9 사이의 숫자이거나 SYMBOLS 에 있는 기호면 떼어 내고(end 를 하나 줄임), 아니면 멈춰요.
            if ((last >= '0' && last <= '9') || SYMBOLS.indexOf(last) >= 0) {
                end--;
            } else {
                break;
            }
        }
        // 처음부터 end 앞까지만 남겨요.
        return text.substring(0, end);
    }

    // 앞의 한 글자(이모지처럼 두 칸을 쓰는 글자도 한 글자)를 뗀 것이에요.
    // (문법) a ? b : c 는 "a 가 맞으면 b, 아니면 c"예요. 빈 글자면 그대로 돌려줘요.
    private static String dropFirst(String text) {
        return text.isEmpty() ? text : text.substring(text.offsetByCodePoints(0, 1));
    }

    // 뒤의 한 글자를 뗀 것이에요. 위와 같은 방식이에요.
    private static String dropLast(String text) {
        return text.isEmpty() ? text : text.substring(0, text.offsetByCodePoints(text.length(), -1));
    }

}
