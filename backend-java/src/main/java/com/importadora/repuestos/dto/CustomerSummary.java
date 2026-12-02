package com.importadora.repuestos.dto;

import java.math.BigDecimal;

/** Cliente visible en el panel (no expone PIN ni hash). */
public record CustomerSummary(
        Long id,
        String name,
        String phone,
        BigDecimal creditLimitBs,
        BigDecimal currentBalanceBs) {
}
