package com.importadora.repuestos.controller;

import com.importadora.repuestos.dto.CustomersReport;
import com.importadora.repuestos.dto.DashboardSummary;
import com.importadora.repuestos.dto.ImportsReport;
import com.importadora.repuestos.dto.ReceivablesReport;
import com.importadora.repuestos.dto.SalesReport;
import com.importadora.repuestos.dto.SamplesReport;
import com.importadora.repuestos.dto.StockReport;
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
        LocalDate end = to == null ? today() : to;
        LocalDate start = from == null ? end.minusDays(DEFAULT_RANGE_DAYS - 1L) : from;
        SalesReport report = reports.sales(start, end, groupBy, customerId, productId, zone);
        if ("csv".equals(kind)) {
            return csv(ReportCsv.sales(report, start, end));
        }
        return ResponseEntity.ok(report);
    }

    @GetMapping("/receivables")
    public ResponseEntity<?> receivables(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false, defaultValue = "json") String format) {
        String kind = requireFormat(format);
        ReceivablesReport report = reports.receivables(q, zone);
        if ("csv".equals(kind)) {
            return csv(ReportCsv.receivables(report, today()));
        }
        return ResponseEntity.ok(report);
    }

    @GetMapping("/stock")
    public ResponseEntity<?> stock(
            @RequestParam(required = false) Boolean lowStock,
            @RequestParam(required = false) String locationType,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false, defaultValue = "json") String format) {
        String kind = requireFormat(format);
        StockReport report = reports.stock(lowStock, locationType, zone);
        if ("csv".equals(kind)) {
            return csv(ReportCsv.stock(report, today()));
        }
        return ResponseEntity.ok(report);
    }

    @GetMapping("/samples")
    public ResponseEntity<?> samples(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false, defaultValue = "json") String format) {
        String kind = requireFormat(format);
        SamplesReport report = reports.samples(from, to);
        if ("csv".equals(kind)) {
            return csv(ReportCsv.samples(report, from, to));
        }
        return ResponseEntity.ok(report);
    }

    @GetMapping("/imports")
    public ResponseEntity<?> imports(
            @RequestParam(required = false, defaultValue = "json") String format) {
        String kind = requireFormat(format);
        ImportsReport report = reports.imports();
        if ("csv".equals(kind)) {
            return csv(ReportCsv.imports(report, today()));
        }
        return ResponseEntity.ok(report);
    }

    @GetMapping("/customers")
    public ResponseEntity<?> customers(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false, defaultValue = "json") String format) {
        String kind = requireFormat(format);
        LocalDate end = to == null ? today() : to;
        LocalDate start = from == null ? end.minusDays(DEFAULT_RANGE_DAYS - 1L) : from;
        CustomersReport report = reports.customers(start, end);
        if ("csv".equals(kind)) {
            return csv(ReportCsv.customers(report, start, end));
        }
        return ResponseEntity.ok(report);
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneOffset.UTC);
    }

    private static ResponseEntity<byte[]> csv(ReportCsv.CsvFile file) {
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(file.filename(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(file.body().getBytes(StandardCharsets.UTF_8));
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
