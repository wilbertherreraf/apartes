package com.importadora.repuestos.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Edicion/anulacion de un pago. Si `voided` es `true` se ignora el resto y el
 * pago queda anulado (no reversible). Si es `false`, se editan los campos.
 */
public record PaymentUpdateRequest(
        Long orderId,
        BigDecimal amountBs,
        String method,
        String reference,
        Instant paymentDate,
        Boolean voided) {
}
