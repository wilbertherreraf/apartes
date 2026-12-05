package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.DashboardSummary;
import com.importadora.repuestos.dto.SalesReport;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.ReportQueryRepository;
import com.importadora.repuestos.repository.ReportQueryRepository.SalesAggregate;
import com.importadora.repuestos.service.ReportService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Reglas de los reportes (spec 8.1): rango por defecto de 30 dias en UTC,
 * `from > to` y `groupBy` fuera de lista blanca responden 422. El SQL vive en
 * {@link ReportQueryRepository}; aqui solo se derivan ticket promedio y neto.
 */
@Service
public class ReportServiceImpl implements ReportService {

    static final int DEFAULT_RANGE_DAYS = 30;
    private static final Set<String> GROUPS = Set.of("day", "week", "month");
    private static final String DEFAULT_GROUP = "day";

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
        if (start.isAfter(end)) {
            throw new BusinessRuleException("from no puede ser mayor que to");
        }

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

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }
}
