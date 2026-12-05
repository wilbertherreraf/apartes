package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.CustomersReport;
import com.importadora.repuestos.dto.DashboardSummary;
import com.importadora.repuestos.dto.ImportsReport;
import com.importadora.repuestos.dto.ReceivablesReport;
import com.importadora.repuestos.dto.ReceivablesReport.ReceivableRow;
import com.importadora.repuestos.dto.SalesReport;
import com.importadora.repuestos.dto.SamplesReport;
import com.importadora.repuestos.dto.StockReport;
import com.importadora.repuestos.exception.BadRequestException;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.ReportQueryRepository;
import com.importadora.repuestos.repository.ReportQueryRepository.CustomersAggregate;
import com.importadora.repuestos.repository.ReportQueryRepository.ImportRaw;
import com.importadora.repuestos.repository.ReportQueryRepository.ImportsAggregate;
import com.importadora.repuestos.repository.ReportQueryRepository.ReceivableRaw;
import com.importadora.repuestos.repository.ReportQueryRepository.SalesAggregate;
import com.importadora.repuestos.repository.ReportQueryRepository.SamplesAggregate;
import com.importadora.repuestos.service.ReportService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Reglas de los reportes (spec 8): rango por defecto de 30 dias en UTC,
 * `from > to` y `groupBy` fuera de lista blanca responden 422. El SQL vive en
 * {@link ReportQueryRepository}; aqui se derivan porcentajes, dias, totales y
 * buckets de antiguedad.
 */
@Service
public class ReportServiceImpl implements ReportService {

    static final int DEFAULT_RANGE_DAYS = 30;
    private static final Set<String> GROUPS = Set.of("day", "week", "month");
    private static final String DEFAULT_GROUP = "day";
    private static final Set<String> LOCATION_TYPES =
            Set.of("MAIN_STORE", "REGIONAL_DISTRIBUTOR", "IN_TRANSIT");
    private static final String CONSIGNMENT = "CONSIGNMENT";
    private static final List<String> AGING_BUCKETS =
            List.of("0-30", "31-60", "61-90", "+90");

    private final ReportQueryRepository queries;

    public ReportServiceImpl(ReportQueryRepository queries) {
        this.queries = queries;
    }

    @Override
    @Transactional(readOnly = true)
    public DashboardSummary summary() {
        return queries.summary(LocalDate.now(ZoneOffset.UTC));
    }

    @Override
    @Transactional(readOnly = true)
    public SalesReport sales(
            LocalDate from,
            LocalDate to,
            String groupBy,
            Long customerId,
            Long productId,
            String zone) {
        LocalDate end = to == null ? LocalDate.now(ZoneOffset.UTC) : to;
        LocalDate start = from == null ? end.minusDays(DEFAULT_RANGE_DAYS - 1L) : from;
        requireOrderedRange(start, end);

        String group = StringUtils.hasText(groupBy)
                ? groupBy.trim().toLowerCase(Locale.ROOT)
                : DEFAULT_GROUP;
        if (!GROUPS.contains(group)) {
            throw new BusinessRuleException("groupBy invalido: " + groupBy);
        }
        String zoneFilter = StringUtils.hasText(zone) ? zone.trim() : null;

        SalesAggregate aggregate =
                queries.sales(start, end, group, customerId, productId, zoneFilter);
        BigDecimal amount = money(aggregate.amountBs());
        BigDecimal returns = money(aggregate.returnsAmountBs());
        BigDecimal averageTicket = aggregate.orders() == 0
                ? money(BigDecimal.ZERO)
                : amount.divide(BigDecimal.valueOf(aggregate.orders()), 2, RoundingMode.HALF_UP);

        return new SalesReport(
                new SalesReport.SalesTotals(
                        amount,
                        aggregate.units(),
                        aggregate.orders(),
                        averageTicket,
                        returns,
                        aggregate.returnsCount(),
                        amount.subtract(returns)),
                aggregate.rows(),
                aggregate.topProducts(),
                aggregate.topCustomers(),
                aggregate.byZone());
    }

    @Override
    @Transactional(readOnly = true)
    public ReceivablesReport receivables(String q, String zone) {
        String term = StringUtils.hasText(q) ? q.trim() : "";
        String zoneFilter = StringUtils.hasText(zone) ? zone.trim() : null;
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        List<ReceivableRow> rows = queries.receivables(term, zoneFilter).stream()
                .map(raw -> toRow(raw, today))
                .toList();
        BigDecimal balance = rows.stream()
                .map(ReceivableRow::balanceBs)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long overLimit = rows.stream()
                .filter(row -> row.creditLimitBs().signum() > 0
                        && row.balanceBs().compareTo(row.creditLimitBs()) > 0)
                .count();
        return new ReceivablesReport(
                new ReceivablesReport.ReceivablesTotals(money(balance), overLimit),
                rows);
    }

    @Override
    @Transactional(readOnly = true)
    public StockReport stock(Boolean lowStock, String locationType, String zone) {
        String location = normalizeLocation(locationType);
        String zoneFilter = StringUtils.hasText(zone) ? zone.trim() : null;
        List<StockReport.StockReportRow> rows = queries.stock(lowStock, location, zoneFilter);

        long quantity = 0;
        long available = 0;
        long lowStockCount = 0;
        BigDecimal valueCost = BigDecimal.ZERO;
        BigDecimal valueSale = BigDecimal.ZERO;
        Map<Long, Integer> reservedByProduct = new HashMap<>();
        Map<String, Aging> aging = new LinkedHashMap<>();
        for (String bucket : AGING_BUCKETS) {
            aging.put(bucket, new Aging());
        }

        for (StockReport.StockReportRow row : rows) {
            quantity += row.quantity();
            available += row.available();
            reservedByProduct.putIfAbsent(row.productId(), row.reserved());
            if (row.lowStock()) {
                lowStockCount++;
            }
            if (row.unitCost() != null) {
                valueCost = valueCost.add(
                        row.unitCost().multiply(BigDecimal.valueOf(row.quantity())));
            }
            if (row.unitPrice() != null) {
                valueSale = valueSale.add(
                        row.unitPrice().multiply(BigDecimal.valueOf(row.quantity())));
            }
            if (row.quantity() > 0 && row.daysInStock() != null) {
                Aging bucket = aging.get(bucket(row.daysInStock()));
                bucket.products.add(row.productId());
                bucket.quantity += row.quantity();
            }
        }
        long reserved = reservedByProduct.values().stream()
                .mapToLong(Integer::longValue)
                .sum();
        List<StockReport.StockAgingRow> agingRows = aging.entrySet().stream()
                .map(entry -> new StockReport.StockAgingRow(
                        entry.getKey(),
                        entry.getValue().products.size(),
                        entry.getValue().quantity))
                .toList();

        return new StockReport(
                new StockReport.StockTotals(
                        quantity,
                        reserved,
                        available,
                        money(valueCost),
                        money(valueSale),
                        lowStockCount),
                rows,
                agingRows);
    }

    @Override
    @Transactional(readOnly = true)
    public SamplesReport samples(LocalDate from, LocalDate to) {
        requireOrderedRange(from, to);
        SamplesAggregate aggregate = queries.samples(from, to);
        long decisions = aggregate.soldCount() + aggregate.returnedCount();
        BigDecimal conversion = decisions == 0
                ? money(BigDecimal.ZERO)
                : BigDecimal.valueOf(aggregate.soldCount())
                        .multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(decisions), 2, RoundingMode.HALF_UP);
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        List<SamplesReport.SampleReportRow> rows = aggregate.rows().stream()
                .map(row -> new SamplesReport.SampleReportRow(
                        row.customerId(),
                        row.ownerName(),
                        row.productId(),
                        row.internalCode(),
                        row.quantity(),
                        row.status(),
                        row.deliveredAt(),
                        ageDays(row, today)))
                .toList();
        return new SamplesReport(
                new SamplesReport.SamplesTotals(
                        aggregate.consignedQty(),
                        aggregate.consignedCount(),
                        aggregate.soldQty(),
                        aggregate.soldCount(),
                        aggregate.returnedQty(),
                        aggregate.returnedCount(),
                        conversion,
                        money(aggregate.consignedValueBs())),
                rows,
                aggregate.byCustomer());
    }

    @Override
    @Transactional(readOnly = true)
    public ImportsReport imports() {
        ImportsAggregate aggregate = queries.imports();
        List<ImportsReport.ImportReportRow> rows = aggregate.rows().stream()
                .map(ReportServiceImpl::toImportRow)
                .toList();
        ImportsReport.ImportReportRow lastPublished = aggregate.lastPublished() == null
                ? null
                : toImportRow(aggregate.lastPublished());
        return new ImportsReport(
                rows,
                aggregate.errorCounts(),
                aggregate.priceChanges(),
                lastPublished);
    }

    @Override
    @Transactional(readOnly = true)
    public CustomersReport customers(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate end = to == null ? today : to;
        LocalDate start = from == null ? end.minusDays(DEFAULT_RANGE_DAYS - 1L) : from;
        requireOrderedRange(start, end);

        CustomersAggregate aggregate = queries.customers(start, end);
        long active = aggregate.rows().stream()
                .filter(CustomersReport.CustomerReportRow::active)
                .count();
        long inactive = aggregate.rows().size() - active;
        Instant cutoff = today.minusDays(60).atStartOfDay(ZoneOffset.UTC).toInstant();
        long withoutPurchase = aggregate.rows().stream()
                .filter(row -> row.active()
                        && (row.lastOrderAt() == null || row.lastOrderAt().isBefore(cutoff)))
                .count();
        return new CustomersReport(
                new CustomersReport.CustomersTotals(
                        active, inactive, aggregate.newInRange(), withoutPurchase),
                aggregate.rows());
    }

    private static ReceivablesReport.ReceivableRow toRow(ReceivableRaw raw, LocalDate today) {
        BigDecimal usage = raw.creditLimitBs() == null || raw.creditLimitBs().signum() == 0
                ? null
                : raw.balanceBs()
                        .multiply(BigDecimal.valueOf(100))
                        .divide(raw.creditLimitBs(), 2, RoundingMode.HALF_UP);
        Integer days = raw.lastPaymentAt() == null
                ? null
                : (int) ChronoUnit.DAYS.between(
                        raw.lastPaymentAt().atZone(ZoneOffset.UTC).toLocalDate(), today);
        return new ReceivablesReport.ReceivableRow(
                raw.customerId(),
                raw.ownerName(),
                raw.phone(),
                raw.zone(),
                money(raw.balanceBs()),
                raw.creditLimitBs(),
                usage,
                raw.lastPaymentAt(),
                days);
    }

    private static ImportsReport.ImportReportRow toImportRow(ImportRaw raw) {
        long published = Math.max(0, raw.rowsTotal() - raw.rowsSkipped());
        return new ImportsReport.ImportReportRow(
                raw.documentId(),
                raw.fileName(),
                raw.profileName(),
                raw.status(),
                raw.publishedAt(),
                raw.rowsTotal(),
                published,
                raw.rowsSkipped());
    }

    private static Integer ageDays(SamplesReport.SampleReportRow row, LocalDate today) {
        if (!CONSIGNMENT.equals(row.status()) || row.deliveredAt() == null) {
            return null;
        }
        return (int) ChronoUnit.DAYS.between(
                row.deliveredAt().atZone(ZoneOffset.UTC).toLocalDate(), today);
    }

    private static String bucket(int days) {
        if (days <= 30) {
            return "0-30";
        }
        if (days <= 60) {
            return "31-60";
        }
        if (days <= 90) {
            return "61-90";
        }
        return "+90";
    }

    /** `null`/blanco no filtra; otro valor debe ser una ubicacion valida (400). */
    private static String normalizeLocation(String locationType) {
        if (!StringUtils.hasText(locationType)) {
            return null;
        }
        String normalized = locationType.trim().toUpperCase(Locale.ROOT);
        if (!LOCATION_TYPES.contains(normalized)) {
            throw new BadRequestException("locationType invalido: " + locationType);
        }
        return normalized;
    }

    private static void requireOrderedRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessRuleException("from no puede ser mayor que to");
        }
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private static final class Aging {
        private final Set<Long> products = new HashSet<>();
        private long quantity;
    }
}
