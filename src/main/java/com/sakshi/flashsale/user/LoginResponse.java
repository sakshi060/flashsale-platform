package com.sakshi.flashsale.user;

public record LoginResponse(String accessToken, String tokenType, long expiresInSeconds) {
}