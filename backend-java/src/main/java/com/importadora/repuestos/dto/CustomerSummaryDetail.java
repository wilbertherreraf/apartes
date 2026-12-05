package com.importadora.repuestos.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Ficha 360 del cliente (spec 7.2): datos, saldos y ultimos movimientos. */
public record CustomerSummaryDetail(
        CustomerResponse customer,
        BigDecimal balanceBs,
        BigDecimal creditLimitBs,
        BigDecimal creditUsagePct,
        Instant lastPaymentAt,
        Integer daysSinceLastPayment,
        Instant lastOrderAt,
        List<OrderSummary> orders,
        List<PaymentSummary> payments,
        List<SampleSummary> samples,
        long openSamples) {
}
