package com.importadora.repuestos.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * @param orderId opcional: si se indica, el pedido debe pertenecer al cliente.
 * @param method  CASH | QR | TRANSFER.
 */
public record PaymentCreateRequest(
        @NotNull(message = "customerId es obligatorio")
        Long customerId,
        Long orderId,
        @NotNull @DecimalMin(value = "0.01", message = "amountBs debe ser mayor a cero")
        BigDecimal amountBs,
        @NotBlank(message = "method es obligatorio")
        String method,
        String reference,
        Instant paymentDate) {
}
