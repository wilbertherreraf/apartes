package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.DashboardSummary;
import com.importadora.repuestos.dto.SalesReport;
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
}
