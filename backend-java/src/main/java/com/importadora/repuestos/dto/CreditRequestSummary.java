package com.importadora.repuestos.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Solicitud de credito con los datos que necesita el aprobador:
 * cliente, limite informativo, saldo y el pedido con sus lineas.
 */
public record CreditRequestSummary(
        Long id,
        String status,
        String rejectionReason,
        Long approvedBy,
        Instant approvalDate,
        Instant createdAt,
        Long customerId,
        String customerName,
        BigDecimal creditLimitBs,
        BigDecimal currentBalanceBs,
        OrderSummary order) {
}
