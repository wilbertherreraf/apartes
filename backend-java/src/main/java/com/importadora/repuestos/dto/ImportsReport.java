package com.importadora.repuestos.dto;

import java.time.Instant;
import java.util.List;

/** Reporte de importaciones (spec 8.7): ultimos 50 documentos. */
public record ImportsReport(
        List<ImportReportRow> rows,
        List<ImportErrorCount> errorCounts,
        PriceChanges priceChanges,
        ImportReportRow lastPublished) {

    public record ImportReportRow(
            Long documentId,
            String fileName,
            String profileName,
            String status,
            Instant publishedAt,
            long rowsTotal,
            long rowsPublished,
            long rowsSkipped) {
    }

    public record ImportErrorCount(String code, long count) {
    }

    public record PriceChanges(long count, long increased, long decreased) {
    }
}
