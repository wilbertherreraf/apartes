package com.importadora.repuestos.dto;

import java.math.BigDecimal;

public record ProductSummary(
        Long id,
        String internalCode,
        String description,
        String brand,
        String compatibleVehicle,
        String referenceOem,
        BigDecimal salePriceBs) {
}
