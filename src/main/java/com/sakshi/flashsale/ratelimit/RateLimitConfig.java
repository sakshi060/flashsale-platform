package com.sakshi.flashsale.ratelimit;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
@EnableConfigurationProperties(OrderRateLimitProperties.class)
public class RateLimitConfig {

    // Spring Security's filter chain runs at order -100; -99 puts us right after it, so the user is already known
    private static final int AFTER_SPRING_SECURITY = -99;

    @Bean
    public FilterRegistrationBean<OrderRateLimitFilter> orderRateLimitFilter(
            RedisRateLimiter limiter, OrderRateLimitProperties properties,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver handlerExceptionResolver) {
        FilterRegistrationBean<OrderRateLimitFilter> registration =
                new FilterRegistrationBean<>(new OrderRateLimitFilter(limiter, properties, handlerExceptionResolver));
        registration.addUrlPatterns("/api/v1/orders");
        registration.setOrder(AFTER_SPRING_SECURITY);
        return registration;
    }
}