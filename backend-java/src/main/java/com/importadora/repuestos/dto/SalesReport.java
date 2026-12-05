package com.importadora.repuestos.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Reporte de ventas (spec 8.3). La venta es una entrega con custodia dentro del
 * rango; un pedido devuelto en el mismo rango no cuenta como venta bruta.
 */
public record SalesReport(
        SalesTotals totals,
        List<SalesPeriodRow> rows,
        List<TopProductRow> topProducts,
        List<TopCustomerRow> topCustomers,
        List<ZoneRow> byZone) {

    public record SalesTotals(
            BigDecimal amountBs,
            long units,
            long orders,
            BigDecimal averageTicketBs,
            BigDecimal returnsAmountBs,
            long returnsCount,
            BigDecimal netAmountBs) {
    }

    public record SalesPeriodRow(
            String period,
            BigDecimal amountBs,
            long units,
            long orders) {
    }

    public record TopProductRow(
            Long productId,
            String internalCode,
            String description,
            long units,
            BigDecimal amountBs) {
    }

    public record TopCustomerRow(
            Long customerId,
            String ownerName,
            String zone,
            BigDecimal amountBs) {
    }

    public record ZoneRow(
            String zone,
            BigDecimal amountBs,
            long orders) {
    }
}
