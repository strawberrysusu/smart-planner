package com.planner.auth;

import java.nio.charset.StandardCharsets;

import com.planner.common.Letters;

public final class SignupValidator {

    private SignupValidator() {
    }

    public static String validate(SignupRequest request) {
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

    public static String passwordError(String password) {
        if (isBlank(password)) {
            return "비밀번호를 입력해 주세요.";
        }
        if (Letters.count(password) < 8) {
            return "비밀번호는 8자 이상이어야 합니다.";
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            return "비밀번호가 너무 깁니다. (영문 72자, 한글 24자 이하)";
        }
        return WeakPasswords.reason(password);
    }

    public static String nicknameError(String rawNickname) {
        if (isBlank(rawNickname)) {
            return "닉네임을 입력해 주세요.";
        }
        String nickname = rawNickname.trim();
        if (Letters.count(nickname) > 20) {
            return "닉네임은 1~20자로 입력해 주세요.";
        }
        if (!Letters.hasLetterOrDigit(nickname)) {
            return "닉네임에는 글자나 숫자가 하나 이상 있어야 합니다.";
        }
        return null;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    static boolean looksLikeEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 0 || email.indexOf('@', at + 1) != -1) {
            return false;
        }
        return isLocalPart(email.substring(0, at)) && isDomain(email.substring(at + 1));
    }

    private static boolean isLocalPart(String local) {
        return local.length() <= 64
                && local.matches("[A-Za-z0-9._%+-]+")
                && !local.startsWith(".") && !local.endsWith(".") && !local.contains("..");
    }

    private static boolean isDomain(String domain) {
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
