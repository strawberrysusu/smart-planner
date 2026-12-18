package com.planner.config;

import java.io.IOException;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

@Component
public class ApiErrorFilter extends OncePerRequestFilter {
    private final ObjectMapper json;

    public ApiErrorFilter(ObjectMapper json) {
        this.json = json;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath() + "/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        String id = UUID.randomUUID().toString();
        response.setHeader("X-Request-ID", id);
        // Interceptors can reject requests before MVC response advice runs.
        var buffer = new ContentCachingResponseWrapper(response) {
            @Override public void sendError(int status) { setStatus(status); }
            @Override public void sendError(int status, String ignored) { setStatus(status); }
        };
        try {
            chain.doFilter(request, buffer);
        } catch (ServletException | RuntimeException failure) {
            logger.error("API request " + id + " failed (" + failure.getClass().getSimpleName() + ")");
            buffer.resetBuffer();
            buffer.setStatus(500);
        }
        int status = buffer.getStatus();
        if (status >= 400) {
            ObjectNode body = json.createObjectNode();
            if (buffer.getContentSize() > 0 && String.valueOf(buffer.getContentType()).contains("json")
                    && json.readTree(buffer.getContentAsByteArray()) instanceof ObjectNode original) {
                body = original;
            }
            HttpStatus http = HttpStatus.resolve(status);
            if (!body.path("message").isString()) body.put("message", "요청을 처리할 수 없습니다.");
            if (!body.path("code").isString() || body.path("code").asString().isBlank()) {
                body.put("code", http == null ? "HTTP_ERROR" : http.name());
            }
            body.put("requestId", id);
            body.put("status", status);
            if (!body.has("details")) {
                var details = body.putArray("details");
                if (status == 400 || status == 422) {
                    details.addObject().put("field", "request").put("message", body.get("message").asString());
                }
            }
            buffer.resetBuffer();
            buffer.setContentType("application/json;charset=UTF-8");
            buffer.getOutputStream().write(json.writeValueAsBytes(body));
        }
        buffer.copyBodyToResponse();
    }
}
