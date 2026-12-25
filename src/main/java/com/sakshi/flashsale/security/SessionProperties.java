package com.sakshi.flashsale.security;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

// Binds auth.session.* from the YAML files
@ConfigurationProperties(prefix = "auth.session")
public record SessionProperties(Duration refreshTokenTtl, int maxPerUser, boolean cookieSecure) {
}