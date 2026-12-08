package com.planner.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

// "지금 요청을 보낸 사람이 몇 번 회원인가"를 세션에서 꺼내는 곳.
// 세션에 넣는 값은 셋이다 (로그인할 때 AuthController 가 넣는다)
// - USER_ID: 회원 번호
// - SESSION_VERSION: 로그인할 때의 로그인 판 번호(users.session_version). 비밀번호를 바꾸면 DB 의 번호가 올라가서,
//   이 번호가 DB 와 다른 세션(다른 브라우저·기기에 남은 로그인)은 문지기 2가 끝낸다
// - LAST_ACTIVE: 사람이 마지막으로 무언가를 한 시각(밀리초). 종 버튼의 1분 조회처럼 사람이 누르지 않은 요청은
//   이 값을 바꾸지 않는다. 30분이 지나면 문지기 2가 세션을 끝낸다
public final class LoginSession {

    // 세션에 회원 번호를 넣고 꺼낼 때 쓰는 이름표
    public static final String USER_ID = "userId";
    public static final String SESSION_VERSION = "sessionVersion";
    public static final String LAST_ACTIVE = "lastActiveAt";
    // 이 세션이 비밀번호를 바꾸는 중일 때만 있는 값: 바꾸고 나면 될 로그인 판 번호 (SettingsController 참고)
    public static final String PENDING_VERSION = "pendingSessionVersion";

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

    // 세션에 적힌 로그인 판 번호 (없으면 0)
    public static int getSessionVersion(HttpSession session) {
        return session.getAttribute(SESSION_VERSION) instanceof Integer version ? version : 0;
    }

}
