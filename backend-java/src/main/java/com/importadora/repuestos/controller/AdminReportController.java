package com.importadora.repuestos.controller;

import com.importadora.repuestos.dto.DashboardSummary;
import com.importadora.repuestos.dto.SalesReport;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.service.ReportService;
import com.importadora.repuestos.util.ReportCsv;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reportes del ADMIN (spec 8). El cockpit solo responde JSON; los reportes con
 * tabla aceptan `format=json|csv`.
 */
@RestController
@RequestMapping("/api/admin/reports")
@PreAuthorize("hasRole('ADMIN')")
public class AdminReportController {

    private static final int DEFAULT_RANGE_DAYS = 30;

    private final ReportService reports;

    public AdminReportController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/summary")
    public DashboardSummary summary() {
        return reports.summary();
    }

    @GetMapping("/sales")
    public ResponseEntity<?> sales(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String groupBy,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false, defaultValue = "json") String format) {
        String kind = requireFormat(format);
        LocalDate end = to == null ? LocalDate.now(ZoneOffset.UTC) : to;
        LocalDate start = from == null ? end.minusDays(DEFAULT_RANGE_DAYS - 1L) : from;
        SalesReport report = reports.sales(start, end, groupBy, customerId, productId, zone);
        if ("csv".equals(kind)) {
            ReportCsv.CsvFile csv = ReportCsv.sales(report, start, end);
            return ResponseEntity.ok()
                    .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                    .header(
                            HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment()
                                    .filename(csv.filename(), StandardCharsets.UTF_8)
                                    .build()
                                    .toString())
                    .body(csv.body().getBytes(StandardCharsets.UTF_8));
        }
        return ResponseEntity.ok(report);
    }

    private static String requireFormat(String format) {
        String value = StringUtils.hasText(format)
                ? format.trim().toLowerCase(Locale.ROOT)
                : "json";
        if (!"json".equals(value) && !"csv".equals(value)) {
            throw new BusinessRuleException("format invalido: " + format);
        }
        return value;
    }
}
