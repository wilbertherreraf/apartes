package com.importadora.repuestos.dto;

/** Usuario del panel: nunca incluye `password_hash` ni refresh tokens. */
public record UserResponse(
        Long id,
        String email,
        String role,
        boolean active,
        Long customerId,
        Long distributorId) {
}
