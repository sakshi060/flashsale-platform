package com.sakshi.flashsale.ratelimit;

import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

// Fixed-window counter in Redis, shared by every copy of the app
@Component
public class RedisRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiter.class);

    // INCR and PEXPIRE in one atomic step inside Redis; returns {count, milliseconds left in the window}
    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> FIXED_WINDOW = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return {count, redis.call('PTTL', KEYS[1])}
            """, List.class);

    private final StringRedisTemplate redis;

    public RedisRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public RateLimitDecision tryAcquire(String key, int limit, Duration window) {
        try {
            List<?> result = redis.execute(FIXED_WINDOW, List.of(key), String.valueOf(window.toMillis()));
            long count = toLong(result.get(0));
            long millisLeft = Math.max(toLong(result.get(1)), 0);
            long retryAfterSeconds = Math.max(1, (millisLeft + 999) / 1000);     // round up, never 0
            return new RateLimitDecision(count <= limit, Math.max(limit - count, 0), retryAfterSeconds);
        } catch (DataAccessException exception) {
            // Fail open: the limiter protects the database, it is not the source of truth for orders
            log.warn("Rate limiter unavailable, allowing request: {}", exception.getMessage());
            return RateLimitDecision.allow(limit);
        }
    }

    // Redis may hand numbers back as Long or as text depending on the serializer; accept both
    private static long toLong(Object value) {
        return Long.parseLong(String.valueOf(value));
    }
}