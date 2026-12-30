package com.team.edumarket.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * In-memory per-IP fixed-window rate limiter for high-risk public and authentication endpoints:
 *  - POST /api/auth/login
 *  - POST /api/auth/register
 *  - POST /api/chatbot/ask
 *  - POST /api/affiliates/track-click
 */
@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final int MAX_TRACKED_KEYS = 10_000;

    private record Rule(String bucket, int maxRequests, long windowSeconds) {}

    private static final class WindowCounter {
        long windowStartMs;
        int count;

        WindowCounter(long windowStartMs, int count) {
            this.windowStartMs = windowStartMs;
            this.count = count;
        }
    }

    private final boolean enabled;
    private final int loginMaxPerMinute;
    private final int registerMaxPerMinute;
    private final int chatbotMaxPerMinute;
    private final int trackClickMaxPerMinute;
    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public RateLimitingFilter(
            @Value("${app.security.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.security.rate-limit.login-per-minute:15}") int loginMaxPerMinute,
            @Value("${app.security.rate-limit.register-per-minute:10}") int registerMaxPerMinute,
            @Value("${app.security.rate-limit.chatbot-per-minute:30}") int chatbotMaxPerMinute,
            @Value("${app.security.rate-limit.track-click-per-minute:60}") int trackClickMaxPerMinute
    ) {
        this.enabled = enabled;
        this.loginMaxPerMinute = loginMaxPerMinute;
        this.registerMaxPerMinute = registerMaxPerMinute;
        this.chatbotMaxPerMinute = chatbotMaxPerMinute;
        this.trackClickMaxPerMinute = trackClickMaxPerMinute;
    }

    public void reset() {
        counters.clear();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!enabled) {
            filterChain.doFilter(request, response);
            return;
        }

        Rule rule = matchRule(request);
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientKey = rule.bucket() + ":" + resolveClientIp(request);
        long nowMs = System.currentTimeMillis();
        long windowMs = rule.windowSeconds() * 1000L;

        if (counters.size() > MAX_TRACKED_KEYS) {
            counters.entrySet().removeIf(e -> nowMs - e.getValue().windowStartMs > windowMs);
        }

        WindowCounter counter = counters.computeIfAbsent(clientKey, k -> new WindowCounter(nowMs, 0));
        long retryAfterSeconds = 0;
        boolean blocked;

        synchronized (counter) {
            if (nowMs - counter.windowStartMs >= windowMs) {
                counter.windowStartMs = nowMs;
                counter.count = 0;
            }
            if (counter.count >= rule.maxRequests()) {
                blocked = true;
                long remainingMs = windowMs - (nowMs - counter.windowStartMs);
                retryAfterSeconds = Math.max(1L, (remainingMs + 999L) / 1000L);
            } else {
                counter.count++;
                blocked = false;
            }
        }

        if (blocked) {
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            response.setContentType("application/json");
            response.getWriter().write(
                    "{\"error\":\"Too many requests. Please try again in " + retryAfterSeconds + " seconds.\"}"
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private Rule matchRule(HttpServletRequest request) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return null;
        }
        String path = request.getRequestURI();
        if ("/api/auth/login".equals(path) || "/api/auth/admin/login".equals(path)) {
            return new Rule("auth-login", loginMaxPerMinute, 60);
        }
        if ("/api/auth/register".equals(path)) {
            return new Rule("auth-register", registerMaxPerMinute, 60);
        }
        if ("/api/chatbot/ask".equals(path)) {
            return new Rule("chatbot-ask", chatbotMaxPerMinute, 60);
        }
        if ("/api/affiliates/track-click".equals(path)) {
            return new Rule("affiliate-track-click", trackClickMaxPerMinute, 60);
        }
        return null;
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma >= 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        String remote = request.getRemoteAddr();
        return (remote == null || remote.isBlank()) ? "unknown" : remote;
    }
}
