package com.importadora.repuestos.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Reporte de muestras (spec 8.6). */
public record SamplesReport(
        SamplesTotals totals,
        List<SampleReportRow> rows,
        List<SampleCustomerRow> byCustomer) {

    public record SamplesTotals(
            long consignedQty,
            long consignedCount,
            long soldQty,
            long soldCount,
            long returnedQty,
            long returnedCount,
            BigDecimal conversionPct,
            BigDecimal consignedValueBs) {
    }

    public record SampleReportRow(
            Long customerId,
            String ownerName,
            Long productId,
            String internalCode,
            int quantity,
            String status,
            Instant deliveredAt,
            Integer ageDays) {
    }

    public record SampleCustomerRow(
            Long customerId,
            String ownerName,
            long consignedQty,
            long soldQty,
            long returnedQty) {
    }
}
