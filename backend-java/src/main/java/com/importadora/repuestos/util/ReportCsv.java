package com.importadora.repuestos.util;

import com.importadora.repuestos.dto.SalesReport;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Exportadores CSV (spec 8.9) sobre {@link Csv}: tabla principal y totales, sin
 * los reportes anidados. Los nombres llevan el rango pedido.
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

    private static String money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value)
                .setScale(2, RoundingMode.HALF_UP)
                .toPlainString();
    }
}
