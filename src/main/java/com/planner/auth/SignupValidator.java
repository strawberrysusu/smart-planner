package com.planner.auth;

import java.nio.charset.StandardCharsets;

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
        if (password.length() < 8) {
            return "비밀번호는 8자 이상이어야 합니다.";
        }
        // BCrypt 는 72바이트까지만 받는다. 영문은 한 글자가 1바이트, 한글은 3바이트다
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            return "비밀번호가 너무 깁니다. (영문 72자, 한글 24자 이하)";
        }
        return null;
    }

    // 닉네임 규칙. 가입할 때와 설정에서 닉네임을 바꿀 때 같이 쓴다. 문제가 없으면 null
    public static String nicknameError(String rawNickname) {
        if (isBlank(rawNickname)) {
            return "닉네임을 입력해 주세요.";
        }
        String nickname = rawNickname.trim();
        if (nickname.length() > 20) {
            return "닉네임은 1~20자로 입력해 주세요.";
        }
        // 기호나 보이지 않는 문자만으로 된 닉네임은 화면에서 누구인지 알아볼 수 없다
        if (!hasLetterOrDigit(nickname)) {
            return "닉네임에는 글자나 숫자가 하나 이상 있어야 합니다.";
        }
        return null;
    }

    // 글자(한글, 영문 등)나 숫자가 하나라도 있으면 true
    private static boolean hasLetterOrDigit(String value) {
        for (char c : value.toCharArray()) {
            if (Character.isLetterOrDigit(c)) {
                return true;
            }
        }
        return false;
    }

    // null 이거나, 빈칸만 있으면 true
    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    // "글자@글자.글자" 모양인지만 본다. 진짜 있는 주소인지는 확인하지 않는다
    private static boolean looksLikeEmail(String email) {
        // 키보드로 치는 영문, 숫자, 기호만 받는다. 빈칸, 한글, 보이지 않는 문자가 끼어 있으면 안 된다
        for (char c : email.toCharArray()) {
            if (c <= ' ' || c > '~') {
                return false;
            }
        }

        // @ 는 딱 한 개, 맨 앞이 아닌 곳에 있어야 한다
        int at = email.indexOf('@');
        if (at <= 0 || email.indexOf('@', at + 1) != -1) {
            return false;
        }

        // @ 뒤쪽에는 점이 있어야 하고, 그 점이 맨 앞이나 맨 끝이면 안 된다
        String domain = email.substring(at + 1);
        int dot = domain.lastIndexOf('.');
        return dot > 0 && dot < domain.length() - 1;
    }

}
