package dev.teamboard.auth.dto;

public record AuthResponse(String accessToken, String tokenType, long expiresIn) {
}
