package com.importadora.repuestos.dto;

/**
 * Ajuste manual de existencia. Sin Bean Validation: el servicio distingue
 * entrada invalida (400) de regla de negocio (422).
 */
public record StockAdjustmentRequest(
        Long productId,
        String locationType,
        Long distributorId,
        Integer quantityDelta,
        Integer minQuantity,
        String note) {
}
