package com.importadora.repuestos.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;

/**
 * Cliente filtrado por rol: APPROVER recibe `informativeCreditLimit`,
 * `currentBalance` y `pinHash` en `null`, y NON_NULL los omite del JSON.
 * CUSTOMER recibe su propio registro con saldo y limite, sin `pinHash`.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CustomerResponse(
        Long id,
        String ownerName,
        String zone,
        String phone,
        String carnet,
        BigDecimal informativeCreditLimit,
        BigDecimal currentBalance,
        boolean active) {
}
