package com.importadora.repuestos.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Reporte de stock valorizado (spec 8.5). `StockReportRow` repite los campos de
 * `StockSummary` porque un record no puede extender otro record.
 */
public record StockReport(StockTotals totals, List<StockReportRow> rows, List<StockAgingRow> aging) {

    public record StockTotals(
            long quantity,
            long reserved,
            long available,
            BigDecimal valueCostBs,
            BigDecimal valueSaleBs,
            long lowStockCount) {
    }

    public record StockReportRow(
            Long stockId,
            Long productId,
            String internalCode,
            String description,
            String brand,
            String locationType,
            Long distributorId,
            String distributorName,
            int quantity,
            int reserved,
            int available,
            int minQuantity,
            boolean lowStock,
            Integer daysInStock,
            BigDecimal unitCost,
            BigDecimal unitPrice,
            int sold30,
            int sold90) {
    }

    public record StockAgingRow(String bucket, long products, long quantity) {
    }
}
