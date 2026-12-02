package com.importadora.repuestos.dto;

import java.math.BigDecimal;
import java.util.List;

public record StagingRowView(
        int rowNumber,
        String supplierCode,
        String description,
        String brand,
        String compatibleVehicle,
        String referenceOem,
        BigDecimal costOriginal,
        Integer piecesPerBundle,
        List<String> errorCodes) {
}
