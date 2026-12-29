package com.sakshi.flashsale.gateway;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

// Answers when the circuit is open or the app cannot be reached; same JSON shape as the app's errors
@RestController
public class FallbackController {

    private static final Logger log = LoggerFactory.getLogger(FallbackController.class);

    record ApiError(String message, String status) {
    }

    record ApiResponse(Object data, ApiError error, Instant timeStamp) {
    }

    @RequestMapping("/fallback/api")
    public Mono<ResponseEntity<ApiResponse>> apiUnavailable(ServerWebExchange exchange) {
        // The gateway stores why the call failed: timeout, connection refused, circuit open...
        Throwable cause = exchange.getAttribute(ServerWebExchangeUtils.CIRCUITBREAKER_EXECUTION_EXCEPTION_ATTR);
        log.warn("Fallback for {}: {}", exchange.getRequest().getPath(), cause == null ? "unknown" : cause.toString());

        ApiResponse body = new ApiResponse(null,
                new ApiError("Service is busy, please retry shortly", "503 SERVICE_UNAVAILABLE"),
                Instant.now());
        return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header("Retry-After", "10")                  // same as the open-state wait
                .body(body));
    }
}