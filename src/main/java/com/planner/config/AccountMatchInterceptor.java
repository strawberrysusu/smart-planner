package com.planner.config;

import org.springframework.web.servlet.HandlerInterceptor;

import com.planner.auth.LoginSession;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 문지기 3: 화면이 "나는 몇 번 회원의 화면이다"라고 적어 보낸 번호(X-Planner-User 머리글)가
// 지금 세션의 회원 번호와 같은지 본다.
//
// 왜 필요한가: 같은 브라우저의 탭들은 로그인 쿠키를 같이 쓴다. 탭 B 에서 로그아웃하고 다른 계정으로 로그인하면
// 쿠키는 새 계정 것으로 바뀌지만, 탭 A 의 화면은 예전 계정의 달력을 그대로 보여 주고 있다.
// 그 화면에서 누른 "일정 추가"가 새 계정에 저장되지 않도록, 번호가 다르면 아무것도 하지 않고 409 로 돌려보낸다.
// 화면은 409 를 받으면 "지금 누구인지"(/api/auth/me)를 다시 물어보고 화면을 새로 그린다.
//
// 머리글이 없는 요청(자동 테스트, curl)은 그대로 통과한다. 남을 막는 보안 장치가 아니라,
// 우리 화면이 엇갈린 계정에 쓰지 않게 하는 장치이기 때문이다 (남의 것을 막는 일은 문지기 2와 세션 회원 번호가 한다)
public class AccountMatchInterceptor implements HandlerInterceptor {

    // 화면이 붙여 보내는 머리글 이름 (frontend/src/api.ts 와 같아야 한다)
    public static final String HEADER = "X-Planner-User";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String claimed = request.getHeader(HEADER);
        if (claimed == null) {
            return true;
        }
        // 문지기 2가 먼저 로그인을 확인했으므로 여기서는 회원 번호가 있다
        Long userId = LoginSession.getUserId(request);
        if (userId != null && claimed.equals(String.valueOf(userId))) {
            return true;
        }

        return accountChanged(response);
    }

    static boolean accountChanged(HttpServletResponse response) throws Exception {
        response.setStatus(HttpServletResponse.SC_CONFLICT);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(
                "{\"message\":\"다른 탭에서 계정이 바뀌었습니다. 화면을 다시 불러옵니다.\",\"code\":\"ACCOUNT_CHANGED\"}");
        return false;
    }

}
