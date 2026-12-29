package com.sakshi.flashsale.gateway;

import java.net.InetSocketAddress;
import java.security.Principal;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import reactor.core.publisher.Mono;

@Configuration
public class RateLimitConfig {

    // One bucket per logged-in user (JWT subject); anonymous callers share a bucket per IP
    @Bean
    public KeyResolver userOrIpKeyResolver() {
        return exchange -> exchange.getPrincipal()
                .map(Principal::getName)                     // the JWT "sub" claim = user id
                .map(userId -> "user:" + userId)
                .switchIfEmpty(Mono.fromSupplier(() -> {
                    InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
                    String ip = remote == null ? "unknown" : remote.getAddress().getHostAddress();
                    return "ip:" + ip;                       // never empty: an empty key would be refused
                }));
    }
}