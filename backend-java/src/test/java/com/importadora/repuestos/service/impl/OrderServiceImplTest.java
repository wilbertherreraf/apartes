package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.OrderCreateRequest;
import com.importadora.repuestos.dto.OrderLineRequest;
import com.importadora.repuestos.dto.OrderSummary;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.CustodyLogEntity;
import com.importadora.repuestos.entity.InventoryMovementEntity;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.entity.OrderEntity;
import com.importadora.repuestos.entity.OrderLineEntity;
import com.importadora.repuestos.entity.RegionalDistributorEntity;
import com.importadora.repuestos.entity.ReservationEntity;
import com.importadora.repuestos.entity.StockEntity;
import com.importadora.repuestos.entity.SupplierReferenceEntity;
import com.importadora.repuestos.entity.UserEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.repository.CreditRequestRepository;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.CustodyLogRepository;
import com.importadora.repuestos.repository.InventoryMovementRepository;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.OrderLineRepository;
import com.importadora.repuestos.repository.OrderRepository;
import com.importadora.repuestos.repository.RegionalDistributorRepository;
import com.importadora.repuestos.repository.ReservationRepository;
import com.importadora.repuestos.repository.StockRepository;
import com.importadora.repuestos.repository.SupplierReferenceRepository;
import com.importadora.repuestos.repository.UserRepository;
import com.importadora.repuestos.service.SettingService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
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

    @Mock
    private StockRepository stock;

    @Mock
    private InventoryMovementRepository movements;

    @Mock
    private ReservationRepository reservations;

    @Mock
    private SettingService settings;

    private OrderServiceImpl service;

    @BeforeEach
    void setUp() {
        OrderStockSupport stockSupport =
                new OrderStockSupport(stock, movements, reservations, products, settings);
        service = new OrderServiceImpl(
                orders, orderLines, products, references, users,
                creditRequests, distributors, customers, custodyLogs,
                passwordEncoder, summaries, stockSupport);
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

        Page<OrderSummary> result = service.list(5L, null, 0, 20);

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

    @Test
    void createReservesOnlyControlledProducts() {
        UserEntity clientUser = mock(UserEntity.class);
        when(clientUser.getCustomerId()).thenReturn(5L);
        when(users.findById(9L)).thenReturn(Optional.of(clientUser));

        UUID clientUuid = UUID.randomUUID();
        when(orders.findByClientUuid(clientUuid)).thenReturn(Optional.empty());
        OrderEntity savedOrder = mock(OrderEntity.class);
        lenient().when(savedOrder.getId()).thenReturn(1L);
        lenient().when(savedOrder.getCustomerId()).thenReturn(5L);
        when(orders.save(any(OrderEntity.class))).thenReturn(savedOrder);

        MasterProductEntity controlled = product(7L, "IMP-7");
        MasterProductEntity uncontrolled = product(8L, "IMP-8");
        when(products.findById(7L)).thenReturn(Optional.of(controlled));
        when(products.findById(8L)).thenReturn(Optional.of(uncontrolled));
        when(references.findByProductIdAndIsCurrentTrue(7L))
                .thenReturn(Optional.of(reference(7L)));
        when(references.findByProductIdAndIsCurrentTrue(8L))
                .thenReturn(Optional.of(reference(8L)));
        when(stock.existsByProductIdAndLocationType(7L, "MAIN_STORE")).thenReturn(true);
        when(stock.existsByProductIdAndLocationType(8L, "MAIN_STORE")).thenReturn(false);
        when(settings.reservationTtlHours()).thenReturn(72);
        stubSummary(savedOrder);

        service.create(new OrderCreateRequest(clientUuid.toString(), "SALE", List.of(
                new OrderLineRequest(7L, 3),
                new OrderLineRequest(8L, 2))), 9L);

        ArgumentCaptor<ReservationEntity> captor =
                ArgumentCaptor.forClass(ReservationEntity.class);
        verify(reservations).save(captor.capture());
        ReservationEntity reservation = captor.getValue();
        assertThat(reservation.getOrderId()).isEqualTo(1L);
        assertThat(reservation.getCustomerId()).isEqualTo(5L);
        assertThat(reservation.getProductId()).isEqualTo(7L);
        assertThat(reservation.getQuantity()).isEqualTo(3);
        assertThat(reservation.getStatus()).isEqualTo("PENDING");
        assertThat(reservation.getExpiresAt()).isAfter(Instant.now());
    }

    @Test
    void confirmMovesPendingReservationsToConfirmed() {
        OrderEntity order = orderWithId(
                OrderEntity.pending(5L, "SALE", UUID.randomUUID()), 1L);
        ReservationEntity reservation = ReservationEntity.pending(
                1L, 5L, 7L, 2, Instant.now().plus(1, ChronoUnit.HOURS));
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        when(reservations.findByOrderIdAndStatus(1L, "PENDING"))
                .thenReturn(List.of(reservation));
        stubSummary(order);

        service.confirm(1L);

        assertThat(reservation.getStatus()).isEqualTo("CONFIRMED");
    }

    @Test
    void deliverDeductsStockWritesExitAndFulfillsReservation() {
        OrderEntity order = orderWithId(confirmedAssignedOrder(), 1L);
        UserEntity distributor = user("DISTRIBUTOR", 7L);
        CustomerEntity cliente = customer("hash");
        StockEntity row = stockRow(100L);
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        when(users.findById(9L)).thenReturn(Optional.of(distributor));
        when(customers.findById(5L)).thenReturn(Optional.of(cliente));
        when(passwordEncoder.matches("1234", "hash")).thenReturn(true);
        when(orderLines.findByOrderIdInOrderByIdAsc(Collections.singletonList(1L)))
                .thenReturn(List.of(line(7L, 3)));
        when(stock.findRow(7L, "MAIN_STORE", null)).thenReturn(Optional.of(row));
        when(stock.addQuantity(eq(100L), eq(-3), any(Instant.class))).thenReturn(1);
        ReservationEntity reservation = ReservationEntity.pending(
                1L, 5L, 7L, 3, Instant.now().plus(1, ChronoUnit.HOURS));
        reservation.confirm();
        when(reservations.findByOrderIdAndStatus(1L, "CONFIRMED"))
                .thenReturn(List.of(reservation));
        stubSummary(order);

        service.deliver(1L, "1234", 9L);

        assertThat(order.getStatus()).isEqualTo("DELIVERED");
        assertThat(reservation.getStatus()).isEqualTo("FULFILLED");
        ArgumentCaptor<InventoryMovementEntity> captor =
                ArgumentCaptor.forClass(InventoryMovementEntity.class);
        verify(movements).save(captor.capture());
        InventoryMovementEntity movement = captor.getValue();
        assertThat(movement.getMovementType()).isEqualTo("EXIT");
        assertThat(movement.getLocationType()).isEqualTo("MAIN_STORE");
        assertThat(movement.getDistributorId()).isNull();
        assertThat(movement.getQuantity()).isEqualTo(3);
        assertThat(movement.getReferenceId()).isEqualTo(1L);
    }

    @Test
    void deliverWithoutEnoughStockThrows422AndKeepsOrderConfirmed() {
        OrderEntity order = orderWithId(confirmedAssignedOrder(), 1L);
        UserEntity distributor = user("DISTRIBUTOR", 7L);
        CustomerEntity cliente = customer("hash");
        StockEntity row = stockRow(100L);
        MasterProductEntity product = product(7L, "IMP-7");
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        when(users.findById(9L)).thenReturn(Optional.of(distributor));
        when(customers.findById(5L)).thenReturn(Optional.of(cliente));
        when(passwordEncoder.matches("1234", "hash")).thenReturn(true);
        when(orderLines.findByOrderIdInOrderByIdAsc(Collections.singletonList(1L)))
                .thenReturn(List.of(line(7L, 6)));
        when(stock.findRow(7L, "MAIN_STORE", null)).thenReturn(Optional.of(row));
        when(stock.addQuantity(eq(100L), eq(-6), any(Instant.class))).thenReturn(0);
        when(products.findById(7L)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> service.deliver(1L, "1234", 9L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("IMP-7");
        assertThat(order.getStatus()).isEqualTo("CONFIRMED");
        verify(movements, never()).save(any());
        verify(custodyLogs, never()).save(any());
    }

    @Test
    void deliverUncontrolledProductDoesNotMoveStock() {
        OrderEntity order = orderWithId(confirmedAssignedOrder(), 1L);
        UserEntity distributor = user("DISTRIBUTOR", 7L);
        CustomerEntity cliente = customer("hash");
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        when(users.findById(9L)).thenReturn(Optional.of(distributor));
        when(customers.findById(5L)).thenReturn(Optional.of(cliente));
        when(passwordEncoder.matches("1234", "hash")).thenReturn(true);
        when(orderLines.findByOrderIdInOrderByIdAsc(Collections.singletonList(1L)))
                .thenReturn(List.of(line(8L, 2)));
        when(stock.findRow(8L, "MAIN_STORE", null)).thenReturn(Optional.empty());
        stubSummary(order);

        service.deliver(1L, "1234", 9L);

        assertThat(order.getStatus()).isEqualTo("DELIVERED");
        verify(stock, never()).addQuantity(any(), anyInt(), any());
        verify(movements, never()).save(any());
        verify(custodyLogs).save(any(CustodyLogEntity.class));
    }

    @Test
    void returnRestoresStockAndWritesReentry() {
        OrderEntity order = orderWithId(confirmedAssignedOrder(), 1L);
        order.deliver();
        UserEntity admin = user("ADMIN", null);
        CustomerEntity cliente = customer("hash");
        StockEntity row = stockRow(100L);
        when(orders.findById(1L)).thenReturn(Optional.of(order));
        when(users.findById(9L)).thenReturn(Optional.of(admin));
        when(customers.findById(5L)).thenReturn(Optional.of(cliente));
        when(passwordEncoder.matches("1234", "hash")).thenReturn(true);
        when(orderLines.findByOrderIdInOrderByIdAsc(Collections.singletonList(1L)))
                .thenReturn(List.of(line(7L, 3)));
        when(stock.findRow(7L, "MAIN_STORE", null)).thenReturn(Optional.of(row));
        when(stock.addQuantity(eq(100L), eq(3), any(Instant.class))).thenReturn(1);
        stubSummary(order);

        service.registerReturn(1L, "1234", 9L);

        assertThat(order.getStatus()).isEqualTo("CANCELLED");
        ArgumentCaptor<InventoryMovementEntity> captor =
                ArgumentCaptor.forClass(InventoryMovementEntity.class);
        verify(movements).save(captor.capture());
        InventoryMovementEntity movement = captor.getValue();
        assertThat(movement.getMovementType()).isEqualTo("REENTRY");
        assertThat(movement.getQuantity()).isEqualTo(3);
        assertThat(movement.getReferenceId()).isEqualTo(1L);
    }

    private static OrderEntity orderWithId(OrderEntity order, Long id) {
        OrderEntity withId = spy(order);
        lenient().when(withId.getId()).thenReturn(id);
        return withId;
    }

    private static OrderLineEntity line(Long productId, int quantity) {
        return new OrderLineEntity(1L, productId, quantity, new BigDecimal("10.00"));
    }

    private static StockEntity stockRow(Long id) {
        StockEntity row = mock(StockEntity.class);
        when(row.getId()).thenReturn(id);
        return row;
    }

    private static MasterProductEntity product(Long id, String internalCode) {
        MasterProductEntity product = mock(MasterProductEntity.class);
        lenient().when(product.getId()).thenReturn(id);
        lenient().when(product.getInternalCode()).thenReturn(internalCode);
        return product;
    }

    private static SupplierReferenceEntity reference(Long productId) {
        return new SupplierReferenceEntity(
                1L, productId, "CODE-" + productId,
                new BigDecimal("10.00"), "BOB", 1, new BigDecimal("12.00"));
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
