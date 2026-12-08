package com.planner.config;

import org.springframework.web.servlet.HandlerInterceptor;

import com.planner.auth.LoginSession;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 문지기 2: 로그인한 사람인지 확인한다. 아니면 컨트롤러까지 보내지 않고 401 로 돌려보낸다
public class LoginCheckInterceptor implements HandlerInterceptor {

    // 컨트롤러보다 먼저 실행된다. true 면 통과, false 면 여기서 끝
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (LoginSession.getUserId(request) == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"message\":\"로그인이 필요합니다.\"}");
            return false;
        }

        return true;
    }

}
