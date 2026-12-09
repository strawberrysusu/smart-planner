package com.planner.auth;

import java.nio.charset.StandardCharsets;

import com.planner.common.Letters;

// 가입할 때 받은 값이 규칙에 맞는지 검사한다.
// 문제가 있으면 화면에 보여 줄 안내 문장을, 문제가 없으면 null 을 돌려준다
public final class SignupValidator {

    private SignupValidator() {
    }

    public static String validate(SignupRequest request) {
        // 하나라도 비어 있으면 더 볼 것 없이 끝낸다
        if (request == null || isBlank(request.email()) || isBlank(request.password()) || isBlank(request.nickname())) {
            return "입력값을 확인해 주세요.";
        }

        String email = request.email().trim();
        if (email.length() > 100) {
            return "이메일은 100자 이하여야 합니다.";
        }
        if (!looksLikeEmail(email)) {
            return "이메일 형식이 올바르지 않습니다.";
        }

        String passwordError = passwordError(request.password());
        if (passwordError != null) {
            return passwordError;
        }
        return nicknameError(request.nickname());
    }

    // 비밀번호 규칙. 가입할 때와 설정에서 비밀번호를 바꿀 때 같이 쓴다. 문제가 없으면 null
    public static String passwordError(String password) {
        if (isBlank(password)) {
            return "비밀번호를 입력해 주세요.";
        }
        // 글자 수는 사람이 보는 글자로 센다 (이모지 4개는 8자가 아니라 4자)
        if (Letters.count(password) < 8) {
            return "비밀번호는 8자 이상이어야 합니다.";
        }
        // BCrypt 는 72바이트까지만 받는다. 영문은 한 글자가 1바이트, 한글은 3바이트다
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            return "비밀번호가 너무 깁니다. (영문 72자, 한글 24자 이하)";
        }
        // 길이가 맞아도 너무 쉬운 비밀번호(aaaaaaaa, 12345678, password1 ...)는 받지 않는다 (WeakPasswords, 독립 리뷰 D9)
        return WeakPasswords.reason(password);
    }

    // 닉네임 규칙. 가입할 때와 설정에서 닉네임을 바꿀 때 같이 쓴다. 문제가 없으면 null
    public static String nicknameError(String rawNickname) {
        if (isBlank(rawNickname)) {
            return "닉네임을 입력해 주세요.";
        }
        String nickname = rawNickname.trim();
        if (Letters.count(nickname) > 20) {
            return "닉네임은 1~20자로 입력해 주세요.";
        }
        // 기호나 보이지 않는 문자(한글 채움 문자 포함)만으로 된 닉네임은 화면에서 누구인지 알아볼 수 없다
        if (!Letters.hasLetterOrDigit(nickname)) {
            return "닉네임에는 글자나 숫자가 하나 이상 있어야 합니다.";
        }
        return null;
    }

    // null 이거나, 빈칸만 있으면 true
    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    // 이메일 모양인지 본다. 진짜 있는 주소인지(메일이 가는지)는 확인하지 않는다.
    // 예: first.last+tag@sub.example.co.kr 는 통과, a@b..com / a@.example.com / a@b/.com 은 거절
    static boolean looksLikeEmail(String email) {
        // @ 는 딱 한 개, 맨 앞이 아닌 곳에 있어야 한다
        int at = email.indexOf('@');
        if (at <= 0 || email.indexOf('@', at + 1) != -1) {
            return false;
        }
        return isLocalPart(email.substring(0, at)) && isDomain(email.substring(at + 1));
    }

    // @ 앞부분: 1~64자, 영문·숫자와 . _ % + - 만. 점으로 시작하거나 끝나면 안 되고, 점 두 개가 붙어 있으면 안 된다
    private static boolean isLocalPart(String local) {
        return local.length() <= 64
                && local.matches("[A-Za-z0-9._%+-]+")
                && !local.startsWith(".") && !local.endsWith(".") && !local.contains("..");
    }

    // @ 뒷부분: 점으로 나눈 칸이 2개 이상(example.com). 칸마다 1~63자 영문·숫자·- 만, - 로 시작하거나 끝나면 안 된다.
    // 마지막 칸(com, kr 같은 것)은 영문 2자 이상
    private static boolean isDomain(String domain) {
        // -1 을 주면 빈칸도 버리지 않고 센다 ("a..com" 은 가운데 빈칸 때문에 거절된다)
        String[] parts = domain.split("\\.", -1);
        if (parts.length < 2) {
            return false;
        }
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 63 || !part.matches("[A-Za-z0-9-]+")
                    || part.startsWith("-") || part.endsWith("-")) {
                return false;
            }
        }
        return parts[parts.length - 1].matches("[A-Za-z]{2,}");
    }

}
