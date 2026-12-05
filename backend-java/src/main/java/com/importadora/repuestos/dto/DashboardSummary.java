package com.importadora.repuestos.dto;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Cockpit del ADMIN (spec 8.2). Todos los montos en Bs con 2 decimales y las
 * fechas interpretadas en UTC.
 */
public record DashboardSummary(
        Map<String, Long> pendingOrdersByType,
        AmountCount pendingCredits,
        AmountCount paymentsToday,
        AmountCount deliveredToday,
        BigDecimal receivablesTotalBs,
        long lowStockCount,
        QuantityCount staleSamples,
        long stagingImports) {

    public record AmountCount(long count, BigDecimal amountBs) {
    }

    public record QuantityCount(long count, long quantity) {
    }
}
