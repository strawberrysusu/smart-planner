package com.planner.config;

import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 문지기 1: 무언가를 바꾸는 요청(POST 등)에 우리 화면이 붙이는 헤더가 있는지 확인한다.
// 다른 사이트가 로그인한 사람 몰래 우리 서버로 요청을 보내는 것(CSRF)을 막기 위한 것이다.
// 다른 사이트의 페이지는 이 헤더를 붙여서 보낼 수 없다 (브라우저가 막는다)
public class CsrfHeaderInterceptor implements HandlerInterceptor {

    // 컨트롤러보다 먼저 실행된다. true 면 통과, false 면 여기서 끝
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        // 읽기만 하는 요청은 검사하지 않는다
        String method = request.getMethod();
        if (method.equals("GET") || method.equals("HEAD") || method.equals("OPTIONS")) {
            return true;
        }

        if (request.getHeader("X-Requested-With") == null) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"message\":\"잘못된 요청입니다.\"}");
            return false;
        }

        return true;
    }

}
