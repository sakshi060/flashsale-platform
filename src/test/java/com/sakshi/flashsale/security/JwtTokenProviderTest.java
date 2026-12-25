package com.sakshi.flashsale.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.sakshi.flashsale.user.Role;
import com.sakshi.flashsale.user.UserEntity;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.security.WeakKeyException;

// Plain unit test: no Spring, no database
class JwtTokenProviderTest {

    private static final String SECRET = "test-secret-that-is-at-least-32-bytes-long!!";

    private final UserEntity user = new UserEntity(7L, "buyer@test.com", "hash", "Buyer", Role.USER);

    @Test
    void generatedToken_carriesTheUserId() {
        JwtTokenProvider provider = provider(SECRET, Duration.ofMinutes(15));

        String token = provider.generateAccessToken(user);

        assertThat(token.split("\\.")).hasSize(3);                 // header.payload.signature
        assertThat(provider.getUserIdFromToken(token)).isEqualTo(7L);
    }

    @Test
    void tokenSignedWithAnotherSecret_isRejected() {
        String foreignToken = provider("another-secret-that-is-at-least-32-bytes!!", Duration.ofMinutes(15))
                .generateAccessToken(user);

        assertThatThrownBy(() -> provider(SECRET, Duration.ofMinutes(15)).getUserIdFromToken(foreignToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void tamperedToken_isRejected() {
        JwtTokenProvider provider = provider(SECRET, Duration.ofMinutes(15));
        String token = provider.generateAccessToken(user);

        assertThatThrownBy(() -> provider.getUserIdFromToken(token + "x"))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void expiredToken_isRejected() {
        JwtTokenProvider provider = provider(SECRET, Duration.ofSeconds(-1));   // already expired
        String token = provider.generateAccessToken(user);

        assertThatThrownBy(() -> provider.getUserIdFromToken(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void shortSecret_failsImmediately() {
        assertThatThrownBy(() -> provider("too-short", Duration.ofMinutes(15)))
                .isInstanceOf(WeakKeyException.class);
    }

    private JwtTokenProvider provider(String secret, Duration ttl) {
        return new JwtTokenProvider(new JwtProperties(secret, ttl));
    }
}