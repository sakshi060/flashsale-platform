package com.sakshi.flashsale.user;

// The user the session belongs to, and the new raw refresh token after rotation
public record RotatedSession(UserEntity user, String refreshToken) {
}