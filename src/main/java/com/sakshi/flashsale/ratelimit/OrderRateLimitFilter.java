package com.sakshi.flashsale.ratelimit;

import java.io.IOException;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.sakshi.flashsale.user.UserEntity;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Runs right after Spring Security, so the logged-in user is known; only POST /api/v1/orders is limited
public class OrderRateLimitFilter extends OncePerRequestFilter {

    private final RedisRateLimiter limiter;
    private final OrderRateLimitProperties properties;
    private final HandlerExceptionResolver handlerExceptionResolver;

    public OrderRateLimitFilter(RedisRateLimiter limiter, OrderRateLimitProperties properties,
                                HandlerExceptionResolver handlerExceptionResolver) {
        this.limiter = limiter;
        this.properties = properties;
        this.handlerExceptionResolver = handlerExceptionResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equals(request.getMethod()) && "/api/v1/orders".equals(request.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        RateLimitDecision decision = limiter.tryAcquire(
                "rate:orders:" + callerKey(request), properties.limit(), properties.window());

        response.setHeader("X-RateLimit-Limit", String.valueOf(properties.limit()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));

        if (!decision.allowed()) {
            // Same JSON error shape as everywhere else, via our @RestControllerAdvice
            handlerExceptionResolver.resolveException(request, response, null,
                    new RateLimitExceededException(decision.retryAfterSeconds()));
            return;
        }
        filterChain.doFilter(request, response);
    }

    // Per user, not per IP: one office IP can hold hundreds of real buyers
    private String callerKey(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof UserEntity user) {
            return "user:" + user.getId();
        }
        return "ip:" + request.getRemoteAddr();
    }
}