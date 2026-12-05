package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.SalesReport;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.ReportQueryRepository;
import com.importadora.repuestos.repository.ReportQueryRepository.SalesAggregate;
import java.math.BigDecimal;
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
