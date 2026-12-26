package com.sakshi.flashsale.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

// Plain unit test: Redis is mocked, so each branch can be forced
class RedisRateLimiterTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final RedisRateLimiter limiter = new RedisRateLimiter(redis);

    @Test
    void firstRequest_isAllowed_withRemainingBudget() {
        when(redis.execute(any(RedisScript.class), anyList(), any())).thenReturn(List.of(1L, 10_000L));

        RateLimitDecision decision = limiter.tryAcquire("rate:test", 5, Duration.ofSeconds(10));

        assertThat(decision.allowed()).isTrue();
        assertThat(decision.remaining()).isEqualTo(4);
    }

    @Test
    void requestOverTheLimit_isDenied_withRetryAfterRoundedUp() {
        when(redis.execute(any(RedisScript.class), anyList(), any())).thenReturn(List.of(6L, 3_200L));

        RateLimitDecision decision = limiter.tryAcquire("rate:test", 5, Duration.ofSeconds(10));

        assertThat(decision.allowed()).isFalse();
        assertThat(decision.remaining()).isZero();
        assertThat(decision.retryAfterSeconds()).isEqualTo(4);       // 3.2s rounds up to 4
    }

    @Test
    void redisDown_failsOpen() {
        when(redis.execute(any(RedisScript.class), anyList(), any()))
                .thenThrow(new RedisConnectionFailureException("Redis is down"));

        assertThat(limiter.tryAcquire("rate:test", 5, Duration.ofSeconds(10)).allowed()).isTrue();
    }
}