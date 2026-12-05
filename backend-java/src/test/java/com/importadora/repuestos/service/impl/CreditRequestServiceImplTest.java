package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.CreditRequestSummary;
import com.importadora.repuestos.dto.OrderSummary;
import com.importadora.repuestos.entity.CreditRequestEntity;
import com.importadora.repuestos.entity.OrderEntity;
import com.importadora.repuestos.entity.ReservationEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.CreditRequestRepository;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.InventoryMovementRepository;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.OrderRepository;
import com.importadora.repuestos.repository.ReservationRepository;
import com.importadora.repuestos.repository.StockRepository;
import com.importadora.repuestos.service.SettingService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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

    @Mock
    private StockRepository stock;

    @Mock
    private InventoryMovementRepository movements;

    @Mock
    private ReservationRepository reservations;

    @Mock
    private MasterProductRepository products;

    @Mock
    private SettingService settings;

    private CreditRequestServiceImpl service;

    @BeforeEach
    void setUp() {
        OrderStockSupport stockSupport =
                new OrderStockSupport(stock, movements, reservations, products, settings);
        service = new CreditRequestServiceImpl(
                creditRequests, orders, customers, summaries, stockSupport);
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

    @Test
    void approveConfirmsReservations() {
        OrderEntity order = orderWithId(pendingCreditOrder(), 10L);
        CreditRequestEntity request = CreditRequestEntity.pending(10L);
        ReservationEntity reservation = ReservationEntity.pending(
                10L, 5L, 7L, 2, Instant.now().plus(1, ChronoUnit.HOURS));
        when(creditRequests.findById(1L)).thenReturn(Optional.of(request));
        when(orders.findById(10L)).thenReturn(Optional.of(order));
        when(reservations.findByOrderIdAndStatus(10L, "PENDING"))
                .thenReturn(List.of(reservation));
        stubSummary(order);

        service.approve(1L, 99L);

        assertThat(reservation.getStatus()).isEqualTo("CONFIRMED");
    }

    @Test
    void rejectCancelsReservations() {
        OrderEntity order = orderWithId(pendingCreditOrder(), 10L);
        CreditRequestEntity request = CreditRequestEntity.pending(10L);
        ReservationEntity reservation = ReservationEntity.pending(
                10L, 5L, 7L, 2, Instant.now().plus(1, ChronoUnit.HOURS));
        reservation.confirm();
        when(creditRequests.findById(1L)).thenReturn(Optional.of(request));
        when(orders.findById(10L)).thenReturn(Optional.of(order));
        when(reservations.findByOrderIdAndStatusIn(10L, List.of("PENDING", "CONFIRMED")))
                .thenReturn(List.of(reservation));
        stubSummary(order);

        service.reject(1L, "sin historial", 99L);

        assertThat(reservation.getStatus()).isEqualTo("CANCELLED");
    }

    private static OrderEntity orderWithId(OrderEntity order, Long id) {
        OrderEntity withId = spy(order);
        lenient().when(withId.getId()).thenReturn(id);
        return withId;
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
