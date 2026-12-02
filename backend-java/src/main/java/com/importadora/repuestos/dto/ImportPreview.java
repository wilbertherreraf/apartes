package com.importadora.repuestos.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ImportPreview(
        Long id,
        String fileName,
        String status,
        BigDecimal porcentajeAdicion,
        BigDecimal tasaCambioUsdBs,
        /** Moneda del costo en el archivo del proveedor: USD | BOB. */
        String priceCurrency,
        BigDecimal fleteTotal,
        BigDecimal aduanaTotal,
        BigDecimal polizaTotal,
        Instant createdAt,
        int totalRows,
        int rowsWithErrors,
        List<StagingRowView> rows) {
}
