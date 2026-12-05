package com.importadora.repuestos.util;

import com.importadora.repuestos.dto.CustomersReport;
import com.importadora.repuestos.dto.ImportsReport;
import com.importadora.repuestos.dto.ReceivablesReport;
import com.importadora.repuestos.dto.SalesReport;
import com.importadora.repuestos.dto.SamplesReport;
import com.importadora.repuestos.dto.StockReport;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Exportadores CSV (spec 8.9) sobre {@link Csv}: tabla principal y totales, sin
 * los reportes anidados. Encabezados en español. Los nombres llevan el rango
 * pedido; los reportes sin rango usan la fecha de hoy.
 */
public final class ReportCsv {

    public record CsvFile(String filename, String body) {
    }

    private ReportCsv() {
    }

    public static CsvFile sales(SalesReport report, LocalDate from, LocalDate to) {
        List<List<String>> rows = new ArrayList<>();
        for (SalesReport.SalesPeriodRow row : report.rows()) {
            rows.add(List.of(
                    row.period(),
                    money(row.amountBs()),
                    String.valueOf(row.units()),
                    String.valueOf(row.orders())));
        }
        SalesReport.SalesTotals totals = report.totals();
        rows.add(List.of(
                "TOTAL",
                money(totals.amountBs()),
                String.valueOf(totals.units()),
                String.valueOf(totals.orders())));
        return new CsvFile(
                "ventas-" + from + "-" + to + ".csv",
                Csv.render(
                        List.of("period", "amountBs", "units", "orders"),
                        rows));
    }

    public static CsvFile receivables(ReceivablesReport report, LocalDate date) {
        List<List<String>> rows = new ArrayList<>();
        for (ReceivablesReport.ReceivableRow row : report.rows()) {
            rows.add(List.of(
                    row.ownerName(),
                    text(row.phone()),
                    text(row.zone()),
                    money(row.balanceBs()),
                    money(row.creditLimitBs()),
                    row.usagePct() == null ? "" : money(row.usagePct()),
                    instant(row.lastPaymentAt()),
                    row.daysSinceLastPayment() == null
                            ? ""
                            : String.valueOf(row.daysSinceLastPayment())));
        }
        ReceivablesReport.ReceivablesTotals totals = report.totals();
        rows.add(List.of(
                "TOTAL SALDO",
                "",
                "",
                money(totals.balanceBs()),
                "",
                "",
                "",
                ""));
        rows.add(List.of(
                "CLIENTES SOBRE LIMITE",
                "",
                "",
                "",
                "",
                "",
                "",
                String.valueOf(totals.overLimitCount())));
        return new CsvFile(
                "cartera-" + date + ".csv",
                Csv.render(
                        List.of(
                                "Cliente",
                                "Telefono",
                                "Zona",
                                "Saldo Bs",
                                "Limite Bs",
                                "Uso %",
                                "Ultimo pago",
                                "Dias sin pago"),
                        rows));
    }

    public static CsvFile stock(StockReport report, LocalDate date) {
        List<List<String>> rows = new ArrayList<>();
        for (StockReport.StockReportRow row : report.rows()) {
            rows.add(List.of(
                    row.internalCode(),
                    row.description(),
                    text(row.brand()),
                    row.locationType(),
                    text(row.distributorName()),
                    String.valueOf(row.quantity()),
                    String.valueOf(row.reserved()),
                    String.valueOf(row.available()),
                    String.valueOf(row.minQuantity()),
                    row.lowStock() ? "SI" : "NO",
                    row.daysInStock() == null ? "" : String.valueOf(row.daysInStock()),
                    row.unitCost() == null ? "" : money(row.unitCost()),
                    row.unitPrice() == null ? "" : money(row.unitPrice()),
                    String.valueOf(row.sold30()),
                    String.valueOf(row.sold90())));
        }
        StockReport.StockTotals totals = report.totals();
        rows.add(List.of(
                "TOTAL",
                "",
                "",
                "",
                "",
                String.valueOf(totals.quantity()),
                String.valueOf(totals.reserved()),
                String.valueOf(totals.available()),
                "",
                String.valueOf(totals.lowStockCount()),
                "",
                "",
                "",
                "",
                ""));
        rows.add(List.of(
                "VALORIZADO COSTO Bs",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                money(totals.valueCostBs()),
                "",
                "",
                ""));
        rows.add(List.of(
                "VALORIZADO VENTA Bs",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                money(totals.valueSaleBs()),
                "",
                ""));
        return new CsvFile(
                "stock-" + date + ".csv",
                Csv.render(
                        List.of(
                                "Codigo",
                                "Descripcion",
                                "Marca",
                                "Ubicacion",
                                "Distribuidor",
                                "Cantidad",
                                "Reservado",
                                "Disponible",
                                "Minimo",
                                "Bajo stock",
                                "Dias en stock",
                                "Costo unitario Bs",
                                "Precio unitario Bs",
                                "Vendido 30d",
                                "Vendido 90d"),
                        rows));
    }

    public static CsvFile samples(SamplesReport report, LocalDate from, LocalDate to) {
        List<List<String>> rows = new ArrayList<>();
        for (SamplesReport.SampleReportRow row : report.rows()) {
            rows.add(List.of(
                    row.ownerName(),
                    row.internalCode(),
                    String.valueOf(row.quantity()),
                    row.status(),
                    instant(row.deliveredAt()),
                    row.ageDays() == null ? "" : String.valueOf(row.ageDays())));
        }
        SamplesReport.SamplesTotals totals = report.totals();
        rows.add(List.of(
                "TOTAL CONSIGNADO",
                "",
                String.valueOf(totals.consignedQty()),
                "",
                "",
                ""));
        rows.add(List.of(
                "TOTAL VENDIDO",
                "",
                String.valueOf(totals.soldQty()),
                "",
                "",
                ""));
        rows.add(List.of(
                "TOTAL DEVUELTO",
                "",
                String.valueOf(totals.returnedQty()),
                "",
                "",
                ""));
        rows.add(List.of(
                "CONVERSION %",
                "",
                money(totals.conversionPct()),
                "",
                "",
                ""));
        return new CsvFile(
                "muestras-" + sampleSuffix(from, to) + ".csv",
                Csv.render(
                        List.of(
                                "Cliente",
                                "Producto",
                                "Cantidad",
                                "Estado",
                                "Entregado",
                                "Dias"),
                        rows));
    }

    public static CsvFile imports(ImportsReport report, LocalDate date) {
        List<List<String>> rows = new ArrayList<>();
        long totalRows = 0;
        long publishedRows = 0;
        long skippedRows = 0;
        for (ImportsReport.ImportReportRow row : report.rows()) {
            rows.add(List.of(
                    text(row.fileName()),
                    text(row.profileName()),
                    row.status(),
                    instant(row.publishedAt()),
                    String.valueOf(row.rowsTotal()),
                    String.valueOf(row.rowsPublished()),
                    String.valueOf(row.rowsSkipped())));
            totalRows += row.rowsTotal();
            publishedRows += row.rowsPublished();
            skippedRows += row.rowsSkipped();
        }
        rows.add(List.of(
                "TOTAL",
                "",
                "",
                "",
                String.valueOf(totalRows),
                String.valueOf(publishedRows),
                String.valueOf(skippedRows)));
        return new CsvFile(
                "importaciones-" + date + ".csv",
                Csv.render(
                        List.of(
                                "Documento",
                                "Perfil",
                                "Estado",
                                "Publicado",
                                "Filas",
                                "Publicadas",
                                "Omitidas"),
                        rows));
    }

    public static CsvFile customers(CustomersReport report, LocalDate from, LocalDate to) {
        List<List<String>> rows = new ArrayList<>();
        for (CustomersReport.CustomerReportRow row : report.rows()) {
            rows.add(List.of(
                    row.ownerName(),
                    text(row.zone()),
                    row.active() ? "SI" : "NO",
                    instant(row.lastOrderAt()),
                    String.valueOf(row.ordersCount()),
                    money(row.amountBs()),
                    money(row.balanceBs())));
        }
        CustomersReport.CustomersTotals totals = report.totals();
        rows.add(List.of(
                "TOTAL ACTIVOS",
                "",
                "",
                "",
                String.valueOf(totals.active()),
                "",
                ""));
        rows.add(List.of(
                "TOTAL INACTIVOS",
                "",
                "",
                "",
                String.valueOf(totals.inactive()),
                "",
                ""));
        rows.add(List.of(
                "NUEVOS EN RANGO",
                "",
                "",
                "",
                String.valueOf(totals.newInRange()),
                "",
                ""));
        rows.add(List.of(
                "SIN COMPRA 60 DIAS",
                "",
                "",
                "",
                String.valueOf(totals.withoutPurchase60()),
                "",
                ""));
        return new CsvFile(
                "clientes-" + from + "-" + to + ".csv",
                Csv.render(
                        List.of(
                                "Cliente",
                                "Zona",
                                "Activo",
                                "Ultimo pedido",
                                "Pedidos",
                                "Monto Bs",
                                "Saldo Bs"),
                        rows));
    }

    private static String sampleSuffix(LocalDate from, LocalDate to) {
        if (from == null && to == null) {
            return LocalDate.now(java.time.ZoneOffset.UTC).toString();
        }
        LocalDate today = LocalDate.now(java.time.ZoneOffset.UTC);
        return (from == null ? today : from) + "-" + (to == null ? today : to);
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static String instant(Instant value) {
        return value == null ? "" : value.toString();
    }

    private static String money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value)
                .setScale(2, RoundingMode.HALF_UP)
                .toPlainString();
    }
}
