package com.sakshi.flashsale.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

// The app is not running here, so a request the gateway lets through fails with 5xx, never 401
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewaySecurityTest {

    private static final String SECRET = "dev-only-secret-change-me-at-least-32-bytes!";

    @Value("${local.server.port}")
    private int port;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void protectedPath_withoutToken_isRejectedAtTheGateway() {
        client.get().uri("/api/v1/orders/1").exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void protectedPath_withForgedToken_isRejected() throws Exception {
        String forged = token("a-completely-different-secret-of-32-bytes!!");

        client.get().uri("/api/v1/orders/1").header("Authorization", "Bearer " + forged).exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void protectedPath_withValidToken_isForwarded() throws Exception {
        client.get().uri("/api/v1/orders/1").header("Authorization", "Bearer " + token(SECRET)).exchange()
                .expectStatus().value(status -> assertThat(status).isNotEqualTo(401));
    }

    @Test
    void publicPath_withoutToken_isForwarded() {
        client.get().uri("/api/v1/flash-sales/live").exchange()
                .expectStatus().value(status -> assertThat(status).isNotEqualTo(401));
    }

    @Test
    void appDown_answersFromTheFallback_withRetryAfter() {
        // the app is not running in this test, so the circuit breaker's fallback must answer
        client.get().uri("/api/v1/flash-sales/live").exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().valueEquals("Retry-After", "10")
                .expectBody().jsonPath("$.error.status").isEqualTo("503 SERVICE_UNAVAILABLE");
    }

    // Signs a token the same way the app does: HS256, subject = user id, short expiry
    private static String token(String secret) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject("1")
                .expirationTime(Date.from(Instant.now().plusSeconds(60)))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }
}