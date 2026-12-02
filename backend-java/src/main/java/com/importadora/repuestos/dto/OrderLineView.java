package com.importadora.repuestos.dto;

import java.math.BigDecimal;

public record OrderLineView(
        Long productId,
        String internalCode,
        String description,
        int quantity,
        BigDecimal unitPriceBs,
        BigDecimal lineTotalBs) {
}
