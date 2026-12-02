package com.importadora.repuestos.dto;

import java.time.Instant;

public record SampleSummary(
        Long id,
        Long customerId,
        String customerName,
        Long productId,
        String internalCode,
        String description,
        int quantity,
        String status,
        Instant deliveredAt,
        Instant returnedAt,
        Instant createdAt) {
}
