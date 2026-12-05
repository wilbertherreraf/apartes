package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.CustomersReport;
import com.importadora.repuestos.dto.DashboardSummary;
import com.importadora.repuestos.dto.ImportsReport;
import com.importadora.repuestos.dto.ReceivablesReport;
import com.importadora.repuestos.dto.SalesReport;
import com.importadora.repuestos.dto.SamplesReport;
import com.importadora.repuestos.dto.StockReport;
import java.time.LocalDate;

public interface ReportService {

    DashboardSummary summary();

    SalesReport sales(
            LocalDate from,
            LocalDate to,
            String groupBy,
            Long customerId,
            Long productId,
            String zone);

    ReceivablesReport receivables(String q, String zone);

    StockReport stock(Boolean lowStock, String locationType, String zone);

    SamplesReport samples(LocalDate from, LocalDate to);

    ImportsReport imports();

    CustomersReport customers(LocalDate from, LocalDate to);
}
