package com.importadora.repuestos.dto;

import java.math.BigDecimal;

/** Cliente visible en selectores del panel (ADMIN). No expone PIN ni hash. */
public record CustomerSummary(
        Long id,
        String ownerName,
        String phone,
        BigDecimal creditLimitBs,
        BigDecimal currentBalanceBs) {
}
