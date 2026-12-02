package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.CreditRequestSummary;
import com.importadora.repuestos.dto.OrderSummary;
import com.importadora.repuestos.entity.CreditRequestEntity;
import com.importadora.repuestos.entity.OrderEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.CreditRequestRepository;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.OrderRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Reglas de la decision manual de credito, sin base de datos. */
@ExtendWith(MockitoExtension.class)
class CreditRequestServiceImplTest {

    @Mock
    private CreditRequestRepository creditRequests;

    @Mock
    private OrderRepository orders;

    @Mock
    private CustomerRepository customers;

    @Mock
    private OrderSummaryAssembler summaries;

    private CreditRequestServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CreditRequestServiceImpl(creditRequests, orders, customers, summaries);
    }

    @Test
    void approveConfirmsOrderAndRecordsApprover() {
        OrderEntity order = pendingCreditOrder();
        CreditRequestEntity request = CreditRequestEntity.pending(10L);
        when(creditRequests.findById(1L)).thenReturn(Optional.of(request));
        when(orders.findById(10L)).thenReturn(Optional.of(order));
        stubSummary(order);

        CreditRequestSummary summary = service.approve(1L, 99L);

        assertThat(summary.status()).isEqualTo("APPROVED");
        assertThat(summary.approvedBy()).isEqualTo(99L);
        assertThat(summary.approvalDate()).isNotNull();
        assertThat(order.getStatus()).isEqualTo("CONFIRMED");
    }

    @Test
    void rejectCancelsOrderAndKeepsReason() {
        OrderEntity order = pendingCreditOrder();
        CreditRequestEntity request = CreditRequestEntity.pending(10L);
        when(creditRequests.findById(1L)).thenReturn(Optional.of(request));
        when(orders.findById(10L)).thenReturn(Optional.of(order));
        stubSummary(order);

        CreditRequestSummary summary = service.reject(1L, "  sin historial  ", 99L);

        assertThat(summary.status()).isEqualTo("REJECTED");
        assertThat(summary.rejectionReason()).isEqualTo("sin historial");
        assertThat(summary.approvedBy()).isNull();
        assertThat(order.getStatus()).isEqualTo("CANCELLED");
    }

    @Test
    void rejectRequiresReason() {
        assertThatThrownBy(() -> service.reject(1L, "   ", 99L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("motivo");
    }

    @Test
    void cannotDecideTwice() {
        CreditRequestEntity request = CreditRequestEntity.pending(10L);
        request.approve(99L, java.time.Instant.now());
        when(creditRequests.findById(1L)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service.approve(1L, 99L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("ya fue");
    }

    @Test
    void rejectsUnknownStatusFilter() {
        assertThatThrownBy(() -> service.list("PAGADO", 0, 20))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Estado");
    }

    private static OrderEntity pendingCreditOrder() {
        return OrderEntity.pending(5L, "CREDIT", UUID.randomUUID());
    }

    private void stubSummary(OrderEntity order) {
        OrderSummary summary = new OrderSummary(
                order.getId(), null, null, null, null, "CREDIT", order.getStatus(),
                java.math.BigDecimal.ZERO, order.getCreatedAt(), List.of());
        when(summaries.toSummaries(anyList())).thenReturn(List.of(summary));
    }
}
