package com.planner.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

// "지금 요청을 보낸 사람이 몇 번 회원인가"를 세션에서 꺼내는 곳.
// 세션에 넣는 값은 회원 번호 하나뿐이다
public final class LoginSession {

    // 세션에 회원 번호를 넣고 꺼낼 때 쓰는 이름표
    public static final String USER_ID = "userId";

    private LoginSession() {
    }

    // 로그인한 사람이면 회원 번호를, 아니면 null 을 돌려준다
    public static Long getUserId(HttpServletRequest request) {
        // false 는 "세션이 없으면 새로 만들지 말고 null 을 달라"는 뜻이다
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }

        Object value = session.getAttribute(USER_ID);
        if (value instanceof Long) {
            return (Long) value;
        }
        return null;
    }

}
