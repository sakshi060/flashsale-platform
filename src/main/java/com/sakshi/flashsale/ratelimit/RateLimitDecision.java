package com.sakshi.flashsale.ratelimit;

// The limiter's answer: may this request go on, how many are left, and when to retry if not
public record RateLimitDecision(boolean allowed, long remaining, long retryAfterSeconds) {

    public static RateLimitDecision allow(int limit) {
        return new RateLimitDecision(true, limit, 0);
    }
}