package com.importadora.repuestos.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentSummary(
        Long id,
        Long customerId,
        String customerName,
        Long orderId,
        BigDecimal amountBs,
        String method,
        String reference,
        Instant paymentDate,
        boolean voided) {
}
