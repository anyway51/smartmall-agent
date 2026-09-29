package com.smartmall.user.dto;

public record AuthResponse(String tokenType, String accessToken, long expiresIn, UserResponse user) {
}
