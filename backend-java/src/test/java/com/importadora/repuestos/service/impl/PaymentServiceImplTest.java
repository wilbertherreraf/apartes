package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.PaymentCreateRequest;
import com.importadora.repuestos.dto.PaymentSummary;
import com.importadora.repuestos.dto.PaymentUpdateRequest;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.OrderEntity;
import com.importadora.repuestos.entity.PaymentEntity;
import com.importadora.repuestos.entity.UserEntity;
import com.importadora.repuestos.exception.BadRequestException;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.OrderLineRepository;
import com.importadora.repuestos.repository.OrderRepository;
import com.importadora.repuestos.repository.PaymentRepository;
import com.importadora.repuestos.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;

/** Reglas de cobros, anulacion y recalculo de saldo, sin base de datos. */
@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    @Mock
    private PaymentRepository payments;

    @Mock
    private CustomerRepository customers;

    @Mock
    private OrderRepository orders;

    @Mock
    private UserRepository users;

    @Mock
    private OrderLineRepository orderLines;

    private PaymentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PaymentServiceImpl(
                payments, customers, orders, users, orderLines,
                new PaymentSummaryAssembler(customers));
    }

    @Test
    void registersPaymentAndRecalculatesBalance() {
        CustomerEntity customer = customer(1L, "Tienda Demo");
        when(customers.findById(1L)).thenReturn(Optional.of(customer));
        when(payments.save(any(PaymentEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(orderLines.sumConfirmedDebtByCustomer(1L)).thenReturn(new BigDecimal("1000.00"));
        when(payments.sumActiveByCustomer(1L)).thenReturn(new BigDecimal("150.50"));

        PaymentSummary summary = service.create(new PaymentCreateRequest(
                1L, null, new BigDecimal("150.50"), " cash ", "  recibo 12 ", null));

        assertThat(summary.method()).isEqualTo("CASH");
        assertThat(summary.amountBs()).isEqualByComparingTo("150.50");
        assertThat(summary.reference()).isEqualTo("recibo 12");
        assertThat(summary.paymentDate()).isNotNull();
        assertThat(summary.customerName()).isEqualTo("Tienda Demo");
        assertThat(summary.voided()).isFalse();
        verify(customer).recalculateBalance(new BigDecimal("849.50"));
        verify(customers).save(customer);
    }

    @Test
    void rejectsUnknownMethod() {
        assertThatThrownBy(() -> service.create(new PaymentCreateRequest(
                1L, null, BigDecimal.TEN, "CHEQUE", null, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Metodo");
    }

    @Test
    void rejectsNonPositiveAmount() {
        assertThatThrownBy(() -> service.create(new PaymentCreateRequest(
                1L, null, BigDecimal.ZERO, "QR", null, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("monto");
    }

    @Test
    void rejectsOrderFromAnotherCustomer() {
        CustomerEntity customer = customer(1L, "Tienda Demo");
        OrderEntity order = mock(OrderEntity.class);
        when(order.getCustomerId()).thenReturn(2L);
        when(customers.findById(1L)).thenReturn(Optional.of(customer));
        when(orders.findById(9L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.create(new PaymentCreateRequest(
                1L, 9L, BigDecimal.TEN, "TRANSFER", null, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no pertenece");
    }

    @Test
    void rejectsMissingOrderWith422() {
        CustomerEntity customer = customer(1L, "Tienda Demo");
        when(customers.findById(1L)).thenReturn(Optional.of(customer));
        when(orders.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(new PaymentCreateRequest(
                1L, 9L, BigDecimal.TEN, "TRANSFER", null, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no existe");
    }

    @Test
    void distributorOnlySeesPaymentsHeReceived() {
        UserEntity user = mock(UserEntity.class);
        when(user.getRole()).thenReturn("DISTRIBUTOR");
        when(user.getDistributorId()).thenReturn(7L);
        when(users.findById(5L)).thenReturn(Optional.of(user));
        PaymentEntity payment = PaymentEntity.register(
                1L, 9L, new BigDecimal("100.50"), "QR", null, Instant.now());
        PageRequest pageable = PageRequest.of(0, 20);
        when(payments.findByReceivedByDistributorIdAndVoidedOrderByPaymentDateDesc(7L, false, pageable))
                .thenReturn(new PageImpl<>(List.of(payment), pageable, 1));
        CustomerEntity customer = customer(1L, "Tienda Demo");
        when(customers.findAllById(List.of(1L))).thenReturn(List.of(customer));

        Page<PaymentSummary> result = service.list(5L, null, 0, 20);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().getFirst().customerName()).isEqualTo("Tienda Demo");
    }

    @Test
    void nonAdminCannotListVoidedPayments() {
        UserEntity user = mock(UserEntity.class);
        when(user.getRole()).thenReturn("CUSTOMER");
        when(users.findById(5L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.list(5L, true, 0, 20))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void voidedPaymentCannotBeModified() {
        PaymentEntity payment = PaymentEntity.register(
                1L, null, BigDecimal.TEN, "QR", null, Instant.now());
        payment.voidIt();
        when(payments.findById(3L)).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> service.update(3L, new PaymentUpdateRequest(
                null, BigDecimal.ONE, "CASH", null, null, false)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("anulado");
    }

    @Test
    void voidingRecalculatesBalance() {
        PaymentEntity payment = PaymentEntity.register(
                1L, null, new BigDecimal("50.00"), "QR", null, Instant.now());
        CustomerEntity customer = customer(1L, "Tienda Demo");
        when(payments.findById(3L)).thenReturn(Optional.of(payment));
        when(customers.findById(1L)).thenReturn(Optional.of(customer));
        when(orderLines.sumConfirmedDebtByCustomer(1L)).thenReturn(new BigDecimal("200.00"));
        when(payments.sumActiveByCustomer(1L)).thenReturn(BigDecimal.ZERO);

        PaymentSummary summary = service.update(3L, new PaymentUpdateRequest(
                null, null, null, null, null, true));

        assertThat(summary.voided()).isTrue();
        verify(customer).recalculateBalance(new BigDecimal("200.00"));
        verify(customers).save(customer);
    }

    private static CustomerEntity customer(Long id, String ownerName) {
        CustomerEntity customer = mock(CustomerEntity.class);
        lenient().when(customer.getId()).thenReturn(id);
        lenient().when(customer.getOwnerName()).thenReturn(ownerName);
        return customer;
    }
}
