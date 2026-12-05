package com.importadora.repuestos.dto;

import java.time.Instant;

/**
 * Reserva de stock con su estado efectivo. `EXPIRED` no se persiste: se calcula
 * cuando una reserva `PENDING` ya paso su `expiresAt` (spec 4.4).
 */
public record ReservationSummary(
        Long id,
        Long customerId,
        String customerName,
        Long productId,
        String internalCode,
        String description,
        int quantity,
        String status,
        String effectiveStatus,
        Instant expiresAt,
        Instant createdAt) {
}
