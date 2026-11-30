package com.bookbee.auth.dto;

public record AuthResponse(
        String message,
        String accessToken,
        String tokenType,
        UserResponse user) {

    public static AuthResponse withToken(String message, String accessToken, UserResponse user) {
        return new AuthResponse(message, accessToken, "Bearer", user);
    }

    public static AuthResponse pending(String message, UserResponse user) {
        return new AuthResponse(message, null, null, user);
    }
}
