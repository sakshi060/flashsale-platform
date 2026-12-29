package com.sakshi.flashsale.gateway;

import java.time.Duration;

import org.springframework.cloud.circuitbreaker.resilience4j.ReactiveResilience4JCircuitBreakerFactory;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;

// Settings in code, not YAML: the k6 rush showed the YAML timeout was not applied and the
// 1 s default time limiter counted busy-but-healthy requests as failures, opening the circuit.
@Configuration
public class ResilienceConfig {

    @Bean
    public Customizer<ReactiveResilience4JCircuitBreakerFactory> flashsaleApiCircuitBreaker() {
        return factory -> factory.configure(builder -> builder
                        .circuitBreakerConfig(CircuitBreakerConfig.custom()
                                .slidingWindowSize(20)                          // judge the last 20 calls
                                .minimumNumberOfCalls(10)                       // no verdict on fewer than 10
                                .failureRateThreshold(50)                       // 50% failed: open the circuit
                                .waitDurationInOpenState(Duration.ofSeconds(10))
                                .permittedNumberOfCallsInHalfOpenState(3)
                                .automaticTransitionFromOpenToHalfOpenEnabled(true)
                                .build())
                        // longer than a request waiting its turn for a DB connection in a rush; shorter than a dead app
                        .timeLimiterConfig(TimeLimiterConfig.custom().timeoutDuration(Duration.ofSeconds(5)).build()),
                "flashsaleApi");
    }
}