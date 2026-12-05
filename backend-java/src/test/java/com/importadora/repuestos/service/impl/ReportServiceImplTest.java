package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.CustomersReport;
import com.importadora.repuestos.dto.ImportsReport;
import com.importadora.repuestos.dto.ReceivablesReport;
import com.importadora.repuestos.dto.SalesReport;
import com.importadora.repuestos.dto.SamplesReport;
import com.importadora.repuestos.dto.StockReport;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.ReportQueryRepository;
import com.importadora.repuestos.repository.ReportQueryRepository.CustomersAggregate;
import com.importadora.repuestos.repository.ReportQueryRepository.ImportRaw;
import com.importadora.repuestos.repository.ReportQueryRepository.ImportsAggregate;
import com.importadora.repuestos.repository.ReportQueryRepository.ReceivableRaw;
import com.importadora.repuestos.repository.ReportQueryRepository.SalesAggregate;
import com.importadora.repuestos.repository.ReportQueryRepository.SamplesAggregate;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReportServiceImplTest {

    @Mock
    private ReportQueryRepository queries;

    private ReportServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ReportServiceImpl(queries);
    }

    @Test
    void defaultRangeIsLast30Days() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        when(queries.sales(today.minusDays(29), today, "day", null, null, null))
                .thenReturn(empty());

        service.sales(null, null, null, null, null, "   ");

        verify(queries).sales(today.minusDays(29), today, "day", null, null, null);
    }

    @Test
    void fromAfterToThrows422() {
        assertThatThrownBy(() -> service.sales(
                LocalDate.of(2026, 12, 5),
                LocalDate.of(2026, 12, 4),
                "day",
                null,
                null,
                null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void invalidGroupByThrows422() {
        assertThatThrownBy(() -> service.sales(
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 4),
                "year",
                null,
                null,
                null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void netIsGrossMinusReturns() {
        when(queries.sales(any(), any(), any(), any(), any(), any()))
                .thenReturn(new SalesAggregate(
                        new BigDecimal("100.00"),
                        10,
                        4,
                        new BigDecimal("30.00"),
                        1,
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of()));

        SalesReport report = service.sales(
                LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 4),
                "day",
                null,
                null,
                null);

        assertThat(report.totals().netAmountBs()).isEqualByComparingTo("70.00");
        assertThat(report.totals().averageTicketBs()).isEqualByComparingTo("25.00");
        assertThat(report.totals().returnsCount()).isEqualTo(1);
    }

    @Test
    void receivablesUsageIsNullWhenLimitIsZero() {
        when(queries.receivables("", null))
                .thenReturn(List.of(rawReceivable(new BigDecimal("100.00"), BigDecimal.ZERO)));

        ReceivablesReport report = service.receivables(null, null);

        assertThat(report.rows()).hasSize(1);
        assertThat(report.rows().getFirst().usagePct()).isNull();
        assertThat(report.totals().balanceBs()).isEqualByComparingTo("100.00");
    }

    @Test
    void receivablesDaysIsNullWhenNoPayments() {
        when(queries.receivables("", null))
                .thenReturn(List.of(rawReceivable(new BigDecimal("50.00"), new BigDecimal("100.00"))));

        ReceivablesReport report = service.receivables(null, null);

        assertThat(report.rows().getFirst().daysSinceLastPayment()).isNull();
        assertThat(report.rows().getFirst().usagePct()).isEqualByComparingTo("50.00");
    }

    @Test
    void stockAgingBucketsSplitAt30_60_90() {
        when(queries.stock(null, null, null)).thenReturn(List.of(
                stockRow(1L, 2, 5),
                stockRow(2L, 3, 45),
                stockRow(3L, 4, 75),
                stockRow(4L, 5, 120),
                stockRow(5L, 0, 10)));

        StockReport report = service.stock(null, null, null);

        assertThat(report.aging())
                .extracting(StockReport.StockAgingRow::bucket, StockReport.StockAgingRow::quantity)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("0-30", 2L),
                        org.assertj.core.groups.Tuple.tuple("31-60", 3L),
                        org.assertj.core.groups.Tuple.tuple("61-90", 4L),
                        org.assertj.core.groups.Tuple.tuple("+90", 5L));
    }

    @Test
    void stockReportDoesNotCountReservedTwice() {
        when(queries.stock(null, null, null)).thenReturn(List.of(
                stockRow(7L, 5, 1),
                stockRow(7L, 4, 2)));

        StockReport report = service.stock(null, null, null);

        assertThat(report.totals().reserved()).isEqualTo(3);
        assertThat(report.totals().quantity()).isEqualTo(9);
    }

    @Test
    void samplesConversionIsZeroWhenNoDecisions() {
        when(queries.samples(any(), any())).thenReturn(new SamplesAggregate(
                0,
                0,
                0,
                0,
                0,
                0,
                BigDecimal.ZERO,
                List.of(),
                List.of()));

        SamplesReport report = service.samples(null, null);

        assertThat(report.totals().conversionPct()).isEqualByComparingTo("0.00");
    }

    @Test
    void importsRowsPublishedIsTotalMinusSkipped() {
        ImportRaw raw = new ImportRaw(
                1L,
                "lista.xlsx",
                "LISTA GENERAL",
                "PUBLISHED",
                Instant.now(),
                10,
                2);
        when(queries.imports()).thenReturn(new ImportsAggregate(
                List.of(raw),
                List.of(),
                new ImportsReport.PriceChanges(0, 0, 0),
                raw));

        ImportsReport report = service.imports();

        assertThat(report.rows().getFirst().rowsPublished()).isEqualTo(8);
        assertThat(report.lastPublished().documentId()).isEqualTo(1L);
    }

    @Test
    void customersWithoutPurchase60CountsActiveOnly() {
        CustomersReport.CustomerReportRow neverOrdered = customerRow(1L, true, null);
        CustomersReport.CustomerReportRow recent = customerRow(2L, true, Instant.now());
        CustomersReport.CustomerReportRow inactive = customerRow(3L, false, null);
        when(queries.customers(any(), any())).thenReturn(new CustomersAggregate(
                2L,
                List.of(neverOrdered, recent, inactive)));

        CustomersReport report = service.customers(null, null);

        assertThat(report.totals().active()).isEqualTo(2);
        assertThat(report.totals().inactive()).isEqualTo(1);
        assertThat(report.totals().newInRange()).isEqualTo(2);
        assertThat(report.totals().withoutPurchase60()).isEqualTo(1);
    }

    private static ReceivableRaw rawReceivable(BigDecimal balance, BigDecimal limit) {
        return new ReceivableRaw(1L, "Tienda", null, null, balance, limit, null);
    }

    private static StockReport.StockReportRow stockRow(
            Long productId, int quantity, int daysInStock) {
        return new StockReport.StockReportRow(
                100L + productId,
                productId,
                "P-" + productId,
                "Producto " + productId,
                null,
                "MAIN_STORE",
                null,
                null,
                quantity,
                3,
                Math.max(0, quantity - 3),
                0,
                false,
                daysInStock,
                null,
                null,
                0,
                0);
    }

    private static CustomersReport.CustomerReportRow customerRow(
            Long id, boolean active, Instant lastOrderAt) {
        return new CustomersReport.CustomerReportRow(
                id,
                "Cliente " + id,
                null,
                active,
                lastOrderAt,
                0,
                BigDecimal.ZERO,
                BigDecimal.ZERO);
    }

    private static SalesAggregate empty() {
        return new SalesAggregate(
                BigDecimal.ZERO,
                0,
                0,
                BigDecimal.ZERO,
                0,
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }
}
