package com.importadora.repuestos.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record ParsedRow(
        int rowNumber,
        String supplierCode,
        String description,
        String brand,
        String compatibleVehicle,
        String referenceOem,
        BigDecimal costOriginal,
        Integer piecesPerBundle,
        Map<String, Object> raw,
        List<String> errorCodes) {

    public boolean hasErrors() {
        return !errorCodes.isEmpty();
    }
}
