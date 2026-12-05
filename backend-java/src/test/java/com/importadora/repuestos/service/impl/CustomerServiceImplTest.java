package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.CustomerRequest;
import com.importadora.repuestos.dto.CustomerResponse;
import com.importadora.repuestos.dto.CustomerSummaryDetail;
import com.importadora.repuestos.dto.OrderSummary;
import com.importadora.repuestos.dto.PaymentSummary;
import com.importadora.repuestos.dto.SampleSummary;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.OrderEntity;
import com.importadora.repuestos.entity.PaymentEntity;
import com.importadora.repuestos.exception.BadRequestException;
import com.importadora.repuestos.exception.ConflictException;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.OrderRepository;
import com.importadora.repuestos.repository.PaymentRepository;
import com.importadora.repuestos.repository.SampleRepository;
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
import org.springframework.security.crypto.password.PasswordEncoder;

/** Reglas del ABM de clientes: validaciones, duplicados y filtrado por rol. */
@ExtendWith(MockitoExtension.class)
class CustomerServiceImplTest {

    @Mock
    private CustomerRepository customers;

    @Mock
    private UserRepository users;

    @Mock
    private OrderRepository orders;

    @Mock
    private PaymentRepository payments;

    @Mock
    private SampleRepository samples;

    @Mock
    private OrderSummaryAssembler orderSummaries;

    @Mock
    private PaymentSummaryAssembler paymentSummaries;

    @Mock
    private SampleSummaryAssembler sampleSummaries;

    @Mock
    private PasswordEncoder passwordEncoder;

    private CustomerServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CustomerServiceImpl(
                customers,
                users,
                orders,
                payments,
                samples,
                orderSummaries,
                paymentSummaries,
                sampleSummaries,
                passwordEncoder);
    }

    @Test
    void createRequiresPin() {
        CustomerRequest request = new CustomerRequest(
                "Tienda Demo", null, null, null, BigDecimal.ZERO, null, true);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("pin");
    }

    @Test
    void createRejectsDuplicateCarnet() {
        when(customers.existsByCarnet("1234567")).thenReturn(true);
        CustomerRequest request = new CustomerRequest(
                "Tienda Demo", null, null, "1234567", BigDecimal.ZERO, "1234", true);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("carnet");
    }

    @Test
    void createHashesPinAndStoresOwnerName() {
        when(passwordEncoder.encode("1234")).thenReturn("hash");
        when(customers.save(any(CustomerEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        CustomerRequest request = new CustomerRequest(
                "  Tienda Demo  ", null, "+59170000000", "1234567-CB", BigDecimal.TEN, "1234", true);

        CustomerResponse response = service.create(request);

        assertThat(response.ownerName()).isEqualTo("Tienda Demo");
        assertThat(response.phone()).isEqualTo("+59170000000");
        assertThat(response.carnet()).isEqualTo("1234567-CB");
        assertThat(response.informativeCreditLimit()).isEqualByComparingTo("10");
    }

    @Test
    void createStoresNullZoneWhenBlank() {
        when(customers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CustomerResponse created = service.create(new CustomerRequest(
                "Tienda Demo", "  ", null, "1234567", new BigDecimal("500"),
                "1234", true));

        assertThat(created.zone()).isNull();
    }

    @Test
    void createTrimsZone() {
        when(customers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CustomerResponse created = service.create(new CustomerRequest(
                "Tienda Demo", "  Cochabamba  ", null, "1234567", BigDecimal.ZERO,
                "1234", true));

        assertThat(created.zone()).isEqualTo("Cochabamba");
    }

    @Test
    void updateStoresTrimmedZone() {
        CustomerEntity customer = CustomerEntity.create(
                "Tienda Demo", null, null, null, BigDecimal.ZERO, "hash", true);
        when(customers.findById(1L)).thenReturn(Optional.of(customer));
        when(customers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CustomerResponse updated = service.update(1L, new CustomerRequest(
                "Tienda Demo", "  La Paz  ", null, null, BigDecimal.ZERO, null, true));

        assertThat(updated.zone()).isEqualTo("La Paz");
    }

    @Test
    void approverListOmitsBalances() {
        CustomerEntity customer = CustomerEntity.create(
                "Tienda Demo", null, null, null, new BigDecimal("500.00"), "hash", true);
        PageRequest pageable = PageRequest.of(0, 20);
        when(customers.searchAdmin("", true, pageable))
                .thenReturn(new PageImpl<>(List.of(customer), pageable, 1));

        Page<CustomerResponse> page = service.list("APPROVER", null, "", 0, 20);

        CustomerResponse response = page.getContent().getFirst();
        assertThat(response.ownerName()).isEqualTo("Tienda Demo");
        assertThat(response.informativeCreditLimit()).isNull();
        assertThat(response.currentBalance()).isNull();
    }

    @Test
    void nonAdminCannotListInactiveCustomers() {
        assertThatThrownBy(() -> service.list("APPROVER", false, "", 0, 20))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void customerCannotListAdminCustomers() {
        assertThatThrownBy(() -> service.list("CUSTOMER", null, "", 0, 20))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void updateRejectsDuplicateCarnet() {
        CustomerEntity customer = CustomerEntity.create(
                "Tienda Demo", null, null, null, BigDecimal.ZERO, "hash", true);
        when(customers.findById(1L)).thenReturn(Optional.of(customer));
        when(customers.existsByCarnetAndIdNot("7654321", 1L)).thenReturn(true);
        CustomerRequest request = new CustomerRequest(
                "Tienda Demo", null, null, "7654321", BigDecimal.ZERO, null, true);

        assertThatThrownBy(() -> service.update(1L, request))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectsInvalidPageSize() {
        assertThatThrownBy(() -> service.list("ADMIN", null, "", 0, 101))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void summaryIncludesBalancesOrdersPaymentsAndSamples() {
        CustomerEntity customer = CustomerEntity.create(
                "Tienda Demo", null, null, null, new BigDecimal("500.00"), "hash", true);
        customer.recalculateBalance(new BigDecimal("150.00"));
        when(customers.findById(1L)).thenReturn(Optional.of(customer));

        Instant paidAt = Instant.parse("2026-12-01T10:00:00Z");
        PaymentEntity payment = PaymentEntity.register(
                1L, null, new BigDecimal("50.00"), "QR", null, paidAt);
        when(payments.findTop1ByCustomerIdAndVoidedFalseOrderByPaymentDateDesc(1L))
                .thenReturn(Optional.of(payment));

        Instant orderedAt = Instant.parse("2026-12-02T10:00:00Z");
        OrderEntity order = mock(OrderEntity.class);
        when(order.getCreatedAt()).thenReturn(orderedAt);
        when(orders.findTop1ByCustomerIdOrderByCreatedAtDesc(1L))
                .thenReturn(Optional.of(order));
        when(orders.findTop20ByCustomerIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(order));
        when(payments.findTop20ByCustomerIdAndVoidedFalseOrderByPaymentDateDesc(1L))
                .thenReturn(List.of(payment));
        when(samples.findTop20ByCustomerIdOrderByCreatedAtDesc(1L)).thenReturn(List.of());
        when(orderSummaries.toSummaries(anyList()))
                .thenReturn(List.of(mock(OrderSummary.class)));
        when(paymentSummaries.toSummaries(anyList()))
                .thenReturn(List.of(mock(PaymentSummary.class)));
        when(sampleSummaries.toSummaries(anyList()))
                .thenReturn(List.of(mock(SampleSummary.class)));
        when(samples.countByCustomerIdAndStatus(1L, "CONSIGNMENT")).thenReturn(3L);

        CustomerSummaryDetail detail = service.summary(1L);

        assertThat(detail.balanceBs()).isEqualByComparingTo("150.00");
        assertThat(detail.creditLimitBs()).isEqualByComparingTo("500.00");
        assertThat(detail.creditUsagePct()).isEqualByComparingTo("30.00");
        assertThat(detail.lastPaymentAt()).isEqualTo(paidAt);
        assertThat(detail.lastOrderAt()).isEqualTo(orderedAt);
        assertThat(detail.orders()).hasSize(1);
        assertThat(detail.payments()).hasSize(1);
        assertThat(detail.samples()).hasSize(1);
        assertThat(detail.openSamples()).isEqualTo(3);
    }

    @Test
    void summaryUsageIsNullWhenLimitIsZero() {
        CustomerEntity customer = CustomerEntity.create(
                "Tienda Demo", null, null, null, BigDecimal.ZERO, "hash", true);
        customer.recalculateBalance(new BigDecimal("100.00"));
        when(customers.findById(1L)).thenReturn(Optional.of(customer));
        when(payments.findTop1ByCustomerIdAndVoidedFalseOrderByPaymentDateDesc(1L))
                .thenReturn(Optional.empty());
        when(orders.findTop1ByCustomerIdOrderByCreatedAtDesc(1L)).thenReturn(Optional.empty());
        when(orders.findTop20ByCustomerIdOrderByCreatedAtDesc(1L)).thenReturn(List.of());
        when(payments.findTop20ByCustomerIdAndVoidedFalseOrderByPaymentDateDesc(1L))
                .thenReturn(List.of());
        when(samples.findTop20ByCustomerIdOrderByCreatedAtDesc(1L)).thenReturn(List.of());
        when(orderSummaries.toSummaries(anyList())).thenReturn(List.of());
        when(paymentSummaries.toSummaries(anyList())).thenReturn(List.of());
        when(sampleSummaries.toSummaries(anyList())).thenReturn(List.of());
        when(samples.countByCustomerIdAndStatus(1L, "CONSIGNMENT")).thenReturn(0L);

        CustomerSummaryDetail detail = service.summary(1L);

        assertThat(detail.creditUsagePct()).isNull();
        assertThat(detail.daysSinceLastPayment()).isNull();
    }

    @Test
    void summaryUnknownCustomerIs404() {
        when(customers.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.summary(99L))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Cliente");
    }
}
