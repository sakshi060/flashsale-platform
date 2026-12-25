package com.sakshi.flashsale.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class RefreshTokensTest {

    @Test
    void generate_givesLongUrlSafeTokens_thatNeverRepeat() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            tokens.add(RefreshTokens.generate());
        }

        assertThat(tokens).hasSize(1000);                                     // no duplicates
        assertThat(tokens.iterator().next()).hasSize(43).matches("[A-Za-z0-9_-]+");  // 32 bytes, base64url
    }

    @Test
    void hash_isStable64CharHex_andDiffersPerToken() {
        String token = RefreshTokens.generate();

        assertThat(RefreshTokens.hash(token)).isEqualTo(RefreshTokens.hash(token)).hasSize(64).matches("[0-9a-f]+");
        assertThat(RefreshTokens.hash(token)).isNotEqualTo(RefreshTokens.hash(token + "x"));
        assertThat(RefreshTokens.hash(token)).isNotEqualTo(token);           // never stored raw
    }
}