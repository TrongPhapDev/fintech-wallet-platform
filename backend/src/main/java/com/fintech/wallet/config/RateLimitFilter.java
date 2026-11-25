package com.fintech.wallet.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fintech.wallet.dto.response.ApiErrorResponse;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.beans.factory.annotation.Value;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Fixed-window request limiter per authenticated user or remote address.
 *
 * Rules:
 *   - Authenticated users: 100 requests/minute
 *   - Auth endpoints (/api/auth/login, /register): 10 requests/minute
 *   - Anonymous: 30 requests/minute by IP
 *
 * Why this matters in fintech:
 *   - Prevents brute-force attacks on login
 *   - Prevents spam transactions
 *   - Protects system under high load
 */
@Slf4j
public class RateLimitFilter implements Filter {

    @Value("${app.rate-limiting.enabled:true}")
    private boolean enabled;

    @Value("${app.rate-limiting.auth-limit:10}")
    private int authLimit;

    @Value("${app.rate-limiting.authenticated-limit:100}")
    private int authenticatedLimit;

    @Value("${app.rate-limiting.anonymous-limit:30}")
    private int anonymousLimit;

    private final ObjectMapper mapper;
    private final Map<String, Window> buckets = new ConcurrentHashMap<>();
    private final AtomicLong lastCleanup = new AtomicLong(-1);

    public RateLimitFilter(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        String path = httpRequest.getRequestURI();

        if (!enabled) {
            chain.doFilter(request, response);
            return;
        }

        // Skip rate limiting for health checks and swagger
        if (path.startsWith("/actuator") || path.startsWith("/swagger") || path.startsWith("/api-docs")) {
            chain.doFilter(request, response);
            return;
        }

        // Determine rate limit key and max requests
        String key;
        int maxRequests;

        if (path.startsWith("/api/auth/")) {
            // Auth endpoints — rate limit by IP (stricter)
            key = "auth:" + httpRequest.getRemoteAddr();
            maxRequests = authLimit;
        } else {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
                // Authenticated user — rate limit by email
                key = "user:" + auth.getName();
                maxRequests = authenticatedLimit;
            } else {
                // Anonymous — rate limit by IP
                key = "anon:" + httpRequest.getRemoteAddr();
                maxRequests = anonymousLimit;
            }
        }

        long now = java.time.Instant.now().getEpochSecond();
        long minute = now / 60;
        long previousCleanup = lastCleanup.get();
        if (previousCleanup < minute && lastCleanup.compareAndSet(previousCleanup, minute)) {
            buckets.entrySet().removeIf(entry -> entry.getValue().minute() < minute);
        }
        Window bucket = buckets.compute(key, (ignored, previous) ->
                previous == null || previous.minute() < minute
                        ? new Window(minute, 1)
                        : new Window(previous.minute(), Math.min(maxRequests + 1, previous.count() + 1)));

        httpResponse.setHeader("X-RateLimit-Limit", String.valueOf(maxRequests));
        httpResponse.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, maxRequests - bucket.count())));
        if (bucket.count() > maxRequests) {
            httpResponse.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            httpResponse.setHeader("Retry-After", String.valueOf(60 - now % 60));
            httpResponse.setContentType("application/json");
            mapper.writeValue(httpResponse.getOutputStream(), ApiErrorResponse.of(429, "RATE_LIMIT_EXCEEDED",
                    "Too many requests. Please try again later.", path));
            return;
        }
        chain.doFilter(request, response);
    }

    private record Window(long minute, int count) {}
}
