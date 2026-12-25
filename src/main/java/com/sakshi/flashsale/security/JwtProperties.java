package com.sakshi.flashsale.security;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

// Binds jwt.secret and jwt.access-token-ttl from the YAML files
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String secret, Duration accessTokenTtl) {
}