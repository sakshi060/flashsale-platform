package com.sakshi.flashsale.user;

// What a login or refresh produces: a short-lived JWT and a long-lived raw refresh token
public record AuthTokens(String accessToken, String refreshToken) {
}