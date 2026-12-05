package com.importadora.repuestos.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Reporte de clientes (spec 8.8). */
public record CustomersReport(CustomersTotals totals, List<CustomerReportRow> rows) {

    public record CustomersTotals(
            long active,
            long inactive,
            long newInRange,
            long withoutPurchase60) {
    }

    public record CustomerReportRow(
            Long customerId,
            String ownerName,
            String zone,
            boolean active,
            Instant lastOrderAt,
            long ordersCount,
            BigDecimal amountBs,
            BigDecimal balanceBs) {
    }
}
