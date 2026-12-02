package com.importadora.repuestos.dto;

import java.math.BigDecimal;

/**
 * @param orderId opcional: si se indica, el pedido debe pertenecer al cliente.
 * @param method  CASH | QR | TRANSFER.
 */
public record PaymentCreateRequest(
        Long customerId,
        Long orderId,
        BigDecimal amountBs,
        String method,
        String reference) {
}
