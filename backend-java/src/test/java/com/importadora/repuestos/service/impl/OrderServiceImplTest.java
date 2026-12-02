package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.OrderSummary;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.CustodyLogEntity;
import com.importadora.repuestos.entity.OrderEntity;
import com.importadora.repuestos.entity.RegionalDistributorEntity;
import com.importadora.repuestos.entity.UserEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.repository.CreditRequestRepository;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.CustodyLogRepository;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.OrderLineRepository;
import com.importadora.repuestos.repository.OrderRepository;
import com.importadora.repuestos.repository.RegionalDistributorRepository;
import com.importadora.repuestos.repository.SupplierReferenceRepository;
import com.importadora.repuestos.repository.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Confirmacion, asignacion y entrega de pedidos, sin base de datos. */
@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {

    @Mock
    private OrderRepository orders;

    @Mock
    private OrderLineRepository orderLines;

    @Mock
    private MasterProductRepository products;

    @Mock
    private SupplierReferenceRepository references;

    @Mock
    private UserRepository users;

    @Mock
    private CreditRequestRepository creditRequests;

    @Mock
    private RegionalDistributorRepository distributors;

    @Mock
    private CustomerRepository customers;

    @Mock
    private CustodyLogRepository custodyLogs;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private OrderSummaryAssembler summaries;

    private OrderServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new OrderServiceImpl(
                orders, orderLines, products, references, users,
                creditRequests, distributors, customers, custodyLogs,
                passwordEncoder, summaries);
    }

    @Test
    void confirmSaleConfirmsPendingOrder() {
        OrderEntity order = OrderEntity.pending(5L, "SALE", UUID.randomUUID());
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        stubSummary(order);

        OrderSummary summary = service.confirm(1L);

        assertThat(summary.status()).isEqualTo("CONFIRMED");
        assertThat(order.getStatus()).isEqualTo("CONFIRMED");
    }

    @Test
    void creditCannotBeConfirmedFromOrders() {
        OrderEntity order = OrderEntity.pending(5L, "CREDIT", UUID.randomUUID());
        when(orders.findById(1L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.confirm(1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("crédito");
        assertThat(order.getStatus()).isEqualTo("PENDING");
    }

    @Test
    void cannotConfirmTwice() {
        OrderEntity order = OrderEntity.pending(5L, "SALE", UUID.randomUUID());
        order.confirm();
        when(orders.findById(1L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.confirm(1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("ya fue");
    }

    @Test
    void unknownOrderIsNotFound() {
        when(orders.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.confirm(99L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void assignDistributorToConfirmedOrder() {
        OrderEntity order = OrderEntity.pending(5L, "SALE", UUID.randomUUID());
        order.confirm();
        RegionalDistributorEntity distributor = distributor(7L, true);
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        when(distributors.findById(7L)).thenReturn(Optional.of(distributor));
        stubSummary(order);
        service.assignDistributor(1L, 7L);

        assertThat(order.getDistributorId()).isEqualTo(7L);
        assertThat(order.getStatus()).isEqualTo("CONFIRMED");
    }

    @Test
    void cannotAssignPendingOrder() {
        OrderEntity order = OrderEntity.pending(5L, "SALE", UUID.randomUUID());
        when(orders.findById(1L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> service.assignDistributor(1L, 7L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("confirmados");
        assertThat(order.getDistributorId()).isNull();
    }

    @Test
    void cannotAssignInactiveDistributor() {
        OrderEntity order = OrderEntity.pending(5L, "SALE", UUID.randomUUID());
        order.confirm();
        RegionalDistributorEntity inactive = distributor(7L, false);
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        when(distributors.findById(7L)).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> service.assignDistributor(1L, 7L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inactivo");
    }

    @Test
    void distributorOnlySeesAssignedOrders() {
        OrderEntity order = OrderEntity.pending(5L, "SALE", UUID.randomUUID());
        order.confirm();
        order.assignDistributor(7L);
        UserEntity user = mock(UserEntity.class);
        when(user.getRole()).thenReturn("DISTRIBUTOR");
        when(user.getDistributorId()).thenReturn(7L);
        when(users.findById(5L)).thenReturn(Optional.of(user));
        Page<OrderEntity> page = new PageImpl<>(List.of(order), PageRequest.of(0, 20), 1);
        when(orders.findByDistributorIdOrderByCreatedAtDesc(7L, PageRequest.of(0, 20)))
                .thenReturn(page);
        when(summaries.toSummaries(anyList())).thenAnswer(invocation -> List.of(new OrderSummary(
                order.getId(), "Tienda Demo", 7L, "Distribuidora Demo", null,
                order.getType(), order.getStatus(), BigDecimal.ZERO,
                order.getCreatedAt(), List.of())));

        Page<OrderSummary> result = service.list(5L, 0, 20);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().getFirst().distributorName()).isEqualTo("Distribuidora Demo");
    }

    @Test
    void deliverWithValidPinMarksOrderAndLogsCustody() {
        OrderEntity order = confirmedAssignedOrder();
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        UserEntity distributor = user("DISTRIBUTOR", 7L);
        when(users.findById(9L)).thenReturn(Optional.of(distributor));
        CustomerEntity cliente = customer("hash");
        when(customers.findById(5L)).thenReturn(Optional.of(cliente));
        when(passwordEncoder.matches("1234", "hash")).thenReturn(true);
        stubSummary(order);

        service.deliver(1L, " 1234 ", 9L);

        assertThat(order.getStatus()).isEqualTo("DELIVERED");
        ArgumentCaptor<CustodyLogEntity> captor = ArgumentCaptor.forClass(CustodyLogEntity.class);
        verify(custodyLogs).save(captor.capture());
        CustodyLogEntity log = captor.getValue();
        assertThat(log.getDistributorId()).isEqualTo(7L);
        assertThat(log.getAction()).isEqualTo("DELIVERY");
        assertThat(log.isPinVerified()).isTrue();
    }

    @Test
    void wrongPinKeepsOrderConfirmed() {
        OrderEntity order = confirmedAssignedOrder();
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        UserEntity admin = user("ADMIN", null);
        when(users.findById(9L)).thenReturn(Optional.of(admin));
        CustomerEntity cliente = customer("hash");
        when(customers.findById(5L)).thenReturn(Optional.of(cliente));
        when(passwordEncoder.matches("9999", "hash")).thenReturn(false);

        assertThatThrownBy(() -> service.deliver(1L, "9999", 9L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("PIN incorrecto");
        assertThat(order.getStatus()).isEqualTo("CONFIRMED");
        verify(custodyLogs, never()).save(any());
    }

    @Test
    void cannotDeliverBeforeConfirming() {
        OrderEntity order = OrderEntity.pending(5L, "SALE", UUID.randomUUID());
        order.assignDistributor(7L);
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        UserEntity admin = user("ADMIN", null);
        when(users.findById(9L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.deliver(1L, "1234", 9L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("confirmado");
        assertThat(order.getStatus()).isEqualTo("PENDING");
    }

    @Test
    void distributorCannotDeliverForeignKeyOrder() {
        OrderEntity order = confirmedAssignedOrder();
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        UserEntity foreign = user("DISTRIBUTOR", 8L);
        when(users.findById(9L)).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> service.deliver(1L, "1234", 9L))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(order.getStatus()).isEqualTo("CONFIRMED");
    }

    @Test
    void cannotDeliverWithoutAssignedDistributor() {
        OrderEntity order = OrderEntity.pending(5L, "SALE", UUID.randomUUID());
        order.confirm();
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        UserEntity admin = user("ADMIN", null);
        when(users.findById(9L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.deliver(1L, "1234", 9L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("reparto");
    }

    @Test
    void cannotDeliverUnknownOrder() {
        when(orders.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deliver(99L, "1234", 9L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void registerReturnCancelsDeliveredOrder() {
        OrderEntity order = confirmedAssignedOrder();
        order.deliver();
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        UserEntity admin = user("ADMIN", null);
        when(users.findById(9L)).thenReturn(Optional.of(admin));
        CustomerEntity cliente = customer("hash");
        when(customers.findById(5L)).thenReturn(Optional.of(cliente));
        when(passwordEncoder.matches("1234", "hash")).thenReturn(true);
        stubSummary(order);

        service.registerReturn(1L, "1234", 9L);

        assertThat(order.getStatus()).isEqualTo("CANCELLED");
        ArgumentCaptor<CustodyLogEntity> captor = ArgumentCaptor.forClass(CustodyLogEntity.class);
        verify(custodyLogs).save(captor.capture());
        assertThat(captor.getValue().getAction()).isEqualTo("RETURN");
        assertThat(captor.getValue().isPinVerified()).isTrue();
    }

    @Test
    void cannotReturnBeforeDelivery() {
        OrderEntity order = confirmedAssignedOrder();
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        UserEntity admin = user("ADMIN", null);
        when(users.findById(9L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.registerReturn(1L, "1234", 9L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("entregado");
        assertThat(order.getStatus()).isEqualTo("CONFIRMED");
    }

    @Test
    void returnWithWrongPinKeepsOrderDelivered() {
        OrderEntity order = confirmedAssignedOrder();
        order.deliver();
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        UserEntity admin = user("ADMIN", null);
        when(users.findById(9L)).thenReturn(Optional.of(admin));
        CustomerEntity cliente = customer("hash");
        when(customers.findById(5L)).thenReturn(Optional.of(cliente));
        when(passwordEncoder.matches("0000", "hash")).thenReturn(false);

        assertThatThrownBy(() -> service.registerReturn(1L, "0000", 9L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("PIN incorrecto");
        assertThat(order.getStatus()).isEqualTo("DELIVERED");
        verify(custodyLogs, never()).save(any());
    }

    @Test
    void distributorCannotReturnForeignKeyOrder() {
        OrderEntity order = confirmedAssignedOrder();
        order.deliver();
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        UserEntity foreign = user("DISTRIBUTOR", 8L);
        when(users.findById(9L)).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> service.registerReturn(1L, "1234", 9L))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(order.getStatus()).isEqualTo("DELIVERED");
    }

    private static OrderEntity confirmedAssignedOrder() {
        OrderEntity order = OrderEntity.pending(5L, "SALE", UUID.randomUUID());
        order.confirm();
        order.assignDistributor(7L);
        return order;
    }

    private static UserEntity user(String role, Long distributorId) {
        UserEntity user = mock(UserEntity.class);
        when(user.getRole()).thenReturn(role);
        lenient().when(user.getDistributorId()).thenReturn(distributorId);
        return user;
    }

    private static CustomerEntity customer(String pinHash) {
        CustomerEntity customer = mock(CustomerEntity.class);
        when(customer.getPinHash()).thenReturn(pinHash);
        return customer;
    }

    private void stubSummary(OrderEntity order) {
        when(summaries.toSummaries(anyList())).thenAnswer(invocation -> List.of(new OrderSummary(
                order.getId(), null, order.getDistributorId(), null, null,
                order.getType(), order.getStatus(), BigDecimal.ZERO,
                order.getCreatedAt(), List.of())));
    }

    private static RegionalDistributorEntity distributor(Long id, boolean active) {
        RegionalDistributorEntity distributor = mock(RegionalDistributorEntity.class);
        lenient().when(distributor.getId()).thenReturn(id);
        when(distributor.isActive()).thenReturn(active);
        return distributor;
    }
}
