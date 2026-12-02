package com.importadora.repuestos.dto;

public record TokenResponse(
        String accessToken,
        String refreshToken,
        long expiresInSeconds) {
}
