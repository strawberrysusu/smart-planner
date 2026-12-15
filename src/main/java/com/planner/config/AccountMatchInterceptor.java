package com.planner.config;

import org.springframework.web.servlet.HandlerInterceptor;

import com.planner.auth.LoginSession;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class AccountMatchInterceptor implements HandlerInterceptor {

    public static final String HEADER = "X-Planner-User";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String claimed = request.getHeader(HEADER);
        if (claimed == null) {
            return true;
        }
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
