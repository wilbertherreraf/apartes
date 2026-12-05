package com.importadora.repuestos.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Cartera por cliente (spec 8.4). Sin paginacion: un cliente por fila. */
public record ReceivablesReport(ReceivablesTotals totals, List<ReceivableRow> rows) {

    public record ReceivablesTotals(BigDecimal balanceBs, long overLimitCount) {
    }

    public record ReceivableRow(
            Long customerId,
            String ownerName,
            String phone,
            String zone,
            BigDecimal balanceBs,
            BigDecimal creditLimitBs,
            BigDecimal usagePct,
            Instant lastPaymentAt,
            Integer daysSinceLastPayment) {
    }
}
