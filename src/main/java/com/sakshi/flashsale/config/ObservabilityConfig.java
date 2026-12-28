package com.sakshi.flashsale.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.observation.ServerRequestObservationContext;

import io.micrometer.observation.ObservationPredicate;

@Configuration
public class ObservabilityConfig {

    // Prometheus scrapes /actuator every 15 s; without this, those scrapes bury real requests in Jaeger
    @Bean
    ObservationPredicate skipActuatorRequests() {
        return (name, context) -> {
            if (context instanceof ServerRequestObservationContext serverContext) {
                return !serverContext.getCarrier().getRequestURI().startsWith("/actuator");
            }
            return true;    // everything else (orders, DB, Redis) is still observed
        };
    }
}