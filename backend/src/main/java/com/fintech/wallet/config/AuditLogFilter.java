package com.fintech.wallet.config;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@Order(2)
@Slf4j
public class AuditLogFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        String path = httpRequest.getRequestURI();

        if (path.startsWith("/actuator") || path.startsWith("/swagger") || path.startsWith("/api-docs")) {
            chain.doFilter(request, response);
            return;
        }

        long startTime = System.currentTimeMillis();

        String method = httpRequest.getMethod();
        String clientIP = getClientIP(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        String idempotencyKey = httpRequest.getHeader("Idempotency-Key");

        try {
            chain.doFilter(request, response);
        } finally {
            long duration = System.currentTimeMillis() - startTime;
            int status = httpResponse.getStatus();

            log.info("AUDIT | {} {} | status={} | duration={}ms | ip={} | ua={} | idempotency={}",
                    method, path, status, duration, clientIP,
                    userAgent != null ? userAgent : "N/A",
                    idempotencyKey != null ? idempotencyKey : "N/A");

            if (duration > 200) {
                log.warn("SLOW_REQUEST | {} {} | duration={}ms | EXCEEDS 200ms TARGET", method, path, duration);
            }

            if (status >= 400) {
                log.warn("ERROR_RESPONSE | {} {} | status={} | ip={}", method, path, status, clientIP);
            }
        }
    }

    private String getClientIP(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
