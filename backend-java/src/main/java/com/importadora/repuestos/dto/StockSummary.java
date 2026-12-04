package com.importadora.repuestos.dto;

import java.math.BigDecimal;

/**
 * Existencia por ubicacion con disponibilidad y alerta de bajo stock.
 * `reserved` es por producto (la reserva retiene MAIN_STORE), no por ubicacion.
 */
public record StockSummary(
        Long stockId,
        Long productId,
        String internalCode,
        String description,
        String brand,
        String locationType,
        Long distributorId,
        String distributorName,
        int quantity,
        int reserved,
        int available,
        int minQuantity,
        boolean lowStock,
        Integer daysInStock,
        BigDecimal unitCost,
        BigDecimal unitPrice) {
}
