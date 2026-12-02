package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.PaymentCreateRequest;
import com.importadora.repuestos.dto.PaymentSummary;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.OrderEntity;
import com.importadora.repuestos.entity.PaymentEntity;
import com.importadora.repuestos.entity.UserEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.OrderRepository;
import com.importadora.repuestos.repository.PaymentRepository;
import com.importadora.repuestos.repository.UserRepository;
import java.math.BigDecimal;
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

/** Reglas del registro de cobros, sin base de datos. */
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

    private PaymentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PaymentServiceImpl(payments, customers, orders, users);
    }

    @Test
    void registersPaymentAndKeepsCustomerBalanceUntouched() {
        CustomerEntity customer = customer(1L, "Tienda Demo");
        when(customers.findById(1L)).thenReturn(Optional.of(customer));
        when(payments.save(any(PaymentEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        PaymentSummary summary = service.create(new PaymentCreateRequest(
                1L, null, new BigDecimal("150.50"), " cash ", "  recibo 12 "));

        assertThat(summary.method()).isEqualTo("CASH");
        assertThat(summary.amountBs()).isEqualByComparingTo("150.50");
        assertThat(summary.reference()).isEqualTo("recibo 12");
        assertThat(summary.paymentDate()).isNotNull();
        assertThat(summary.customerName()).isEqualTo("Tienda Demo");
    }

    @Test
    void rejectsUnknownMethod() {
        assertThatThrownBy(() -> service.create(new PaymentCreateRequest(
                1L, null, BigDecimal.TEN, "CHEQUE", null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Método");
    }

    @Test
    void rejectsNonPositiveAmount() {
        assertThatThrownBy(() -> service.create(new PaymentCreateRequest(
                1L, null, BigDecimal.ZERO, "QR", null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("monto");
    }

    @Test
    void rejectsOrderFromAnotherCustomer() {
        CustomerEntity customer = mock(CustomerEntity.class);
        when(customer.getId()).thenReturn(1L);
        OrderEntity order = mock(OrderEntity.class);
        when(order.getCustomerId()).thenReturn(2L);
        when(customers.findById(1L)).thenReturn(Optional.of(customer));
        when(orders.findById(9L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.create(new PaymentCreateRequest(
                1L, 9L, BigDecimal.TEN, "TRANSFER", null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no pertenece");
    }

    @Test
    void distributorOnlySeesPaymentsOfHisZone() {
        UserEntity user = mock(UserEntity.class);
        when(user.getRole()).thenReturn("DISTRIBUTOR");
        when(user.getDistributorId()).thenReturn(7L);
        when(users.findById(5L)).thenReturn(Optional.of(user));
        PaymentEntity payment = PaymentEntity.register(
                1L, 9L, new BigDecimal("100.50"), "QR", null);
        PageRequest pageable = PageRequest.of(0, 20);
        when(payments.findForDistributor(7L, pageable))
                .thenReturn(new PageImpl<>(List.of(payment), pageable, 1));
        CustomerEntity customer = customer(1L, "Tienda Demo");
        when(customers.findAllById(List.of(1L))).thenReturn(List.of(customer));

        Page<PaymentSummary> result = service.list(5L, 0, 20);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().getFirst().customerName()).isEqualTo("Tienda Demo");
    }

    private static CustomerEntity customer(Long id, String name) {
        CustomerEntity customer = mock(CustomerEntity.class);
        when(customer.getId()).thenReturn(id);
        when(customer.getName()).thenReturn(name);
        return customer;
    }
}
