package com.importadora.repuestos.dto;

import java.time.Instant;

/** Fila de la bitacora de entradas y salidas de stock. */
public record MovementSummary(
        Long id,
        Long productId,
        String internalCode,
        String locationType,
        String distributorName,
        String movementType,
        int quantity,
        Long referenceId,
        String note,
        Instant createdAt) {
}
