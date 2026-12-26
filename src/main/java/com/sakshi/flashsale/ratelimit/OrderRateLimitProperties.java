package com.sakshi.flashsale.ratelimit;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

// Binds rate-limit.orders.* from application.yml
@ConfigurationProperties(prefix = "rate-limit.orders")
public record OrderRateLimitProperties(int limit, Duration window) {
}