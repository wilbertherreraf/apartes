package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.OrderCreateRequest;
import com.importadora.repuestos.dto.OrderLineRequest;
import com.importadora.repuestos.dto.OrderSummary;
import com.importadora.repuestos.entity.CreditRequestEntity;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.CustodyLogEntity;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.entity.OrderEntity;
import com.importadora.repuestos.entity.OrderLineEntity;
import com.importadora.repuestos.entity.RegionalDistributorEntity;
import com.importadora.repuestos.entity.SupplierReferenceEntity;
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
import com.importadora.repuestos.service.OrderService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Pedidos del cliente. El precio SIEMPRE lo pone el servidor (precio vigente),
 * nunca el movil. client_uuid hace el POST idempotente: reintentar la cola
 * offline no duplica pedidos.
 */
@Service
public class OrderServiceImpl implements OrderService {

    private static final Set<String> TYPES = Set.of("SALE", "CREDIT", "SAMPLE");
    private static final int MAX_PAGE_SIZE = 100;

    private final OrderRepository orders;
    private final OrderLineRepository orderLines;
    private final MasterProductRepository products;
    private final SupplierReferenceRepository references;
    private final UserRepository users;
    private final CreditRequestRepository creditRequests;
    private final RegionalDistributorRepository distributors;
    private final CustomerRepository customers;
    private final CustodyLogRepository custodyLogs;
    private final PasswordEncoder passwordEncoder;
    private final OrderSummaryAssembler summaries;
    private final OrderStockSupport stockSupport;

    public OrderServiceImpl(
            OrderRepository orders,
            OrderLineRepository orderLines,
            MasterProductRepository products,
            SupplierReferenceRepository references,
            UserRepository users,
            CreditRequestRepository creditRequests,
            RegionalDistributorRepository distributors,
            CustomerRepository customers,
            CustodyLogRepository custodyLogs,
            PasswordEncoder passwordEncoder,
            OrderSummaryAssembler summaries,
            OrderStockSupport stockSupport) {
        this.orders = orders;
        this.orderLines = orderLines;
        this.products = products;
        this.references = references;
        this.users = users;
        this.creditRequests = creditRequests;
        this.distributors = distributors;
        this.customers = customers;
        this.custodyLogs = custodyLogs;
        this.passwordEncoder = passwordEncoder;
        this.summaries = summaries;
        this.stockSupport = stockSupport;
    }

    @Override
    @Transactional
    public OrderSummary create(OrderCreateRequest request, Long userId) {
        if (request == null || request.lines() == null || request.lines().isEmpty()) {
            throw new BusinessRuleException("El pedido no tiene líneas");
        }
        UUID clientUuid = parseUuid(request.clientUuid());
        String type = StringUtils.hasText(request.type())
                ? request.type().trim().toUpperCase(Locale.ROOT)
                : "SALE";
        if (!TYPES.contains(type)) {
            throw new BusinessRuleException("Tipo de pedido inválido: " + type);
        }

        UserEntity user = users.findById(userId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        if (user.getCustomerId() == null) {
            throw new BusinessRuleException("El usuario no tiene cliente asociado");
        }

        // Idempotencia: el mismo client_uuid devuelve el pedido ya creado.
        Optional<OrderEntity> existing = orders.findByClientUuid(clientUuid);
        if (existing.isPresent()) {
            OrderEntity order = existing.get();
            if (!order.getCustomerId().equals(user.getCustomerId())) {
                throw new BusinessRuleException("client_uuid ya usado por otro cliente");
            }
            return summaries.toSummaries(List.of(order)).getFirst();
        }

        OrderEntity order = orders.save(
                OrderEntity.pending(user.getCustomerId(), type, clientUuid));

        List<OrderLineEntity> savedLines = new ArrayList<>();
        for (OrderLineRequest line : request.lines()) {
            if (line == null || line.productId() == null) {
                throw new BusinessRuleException("Línea de pedido sin producto");
            }
            if (line.quantity() == null || line.quantity() <= 0) {
                throw new BusinessRuleException("Cantidad inválida en el pedido");
            }
            MasterProductEntity product = products.findById(line.productId())
                    .orElseThrow(() -> new NotFoundException(
                            "Producto no encontrado: " + line.productId()));
            BigDecimal price = references.findByProductIdAndIsCurrentTrue(product.getId())
                    .map(SupplierReferenceEntity::getSalePriceBs)
                    .orElseThrow(() -> new BusinessRuleException(
                            "Producto sin precio vigente: " + product.getInternalCode()));
            OrderLineEntity savedLine = new OrderLineEntity(
                    order.getId(), product.getId(), line.quantity(), price);
            orderLines.save(savedLine);
            savedLines.add(savedLine);
        }

        // Los SKU controlados retienen MAIN_STORE desde que nace el pedido.
        stockSupport.reserveForOrder(order, savedLines);

        // El credito no se otorga solo: nace PENDING y lo decide un APPROVER.
        if ("CREDIT".equals(type)) {
            creditRequests.save(CreditRequestEntity.pending(order.getId()));
        }

        return summaries.toSummaries(List.of(order)).getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<OrderSummary> list(Long userId, Long customerId, int page, int size) {
        UserEntity user = users.findById(userId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        PageRequest pageable = PageRequest.of(
                Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE));

        Page<OrderEntity> found;
        if ("ADMIN".equals(user.getRole())) {
            found = customerId == null
                    ? orders.findAllByOrderByCreatedAtDesc(pageable)
                    : orders.findByCustomerIdOrderByCreatedAtDesc(customerId, pageable);
        } else if ("DISTRIBUTOR".equals(user.getRole())) {
            if (user.getDistributorId() == null) {
                throw new BusinessRuleException("El usuario no tiene distribuidor asociado");
            }
            found = orders.findByDistributorIdOrderByCreatedAtDesc(
                    user.getDistributorId(), pageable);
        } else {
            if (user.getCustomerId() == null) {
                throw new BusinessRuleException("El usuario no tiene cliente asociado");
            }
            found = orders.findByCustomerIdOrderByCreatedAtDesc(user.getCustomerId(), pageable);
        }
        return new PageImpl<>(
                summaries.toSummaries(found.getContent()), pageable, found.getTotalElements());
    }

    /**
     * Confirmación manual desde el panel. El crédito no se confirma aquí: su
     * decision vive en credit_requests (aprobación o rechazo del APPROVER).
     */
    @Override
    @Transactional
    public OrderSummary confirm(Long id) {
        OrderEntity order = orders.findById(id)
                .orElseThrow(() -> new NotFoundException("Pedido no encontrado"));
        if (!"PENDING".equals(order.getStatus())) {
            throw new BusinessRuleException("El pedido ya fue decidido");
        }
        if ("CREDIT".equals(order.getType())) {
            throw new BusinessRuleException(
                    "El pedido a crédito se decide en solicitudes de crédito");
        }
        order.confirm();
        orders.save(order);
        stockSupport.confirmReservations(order.getId());
        return summaries.toSummaries(List.of(order)).getFirst();
    }

    /**
     * El ADMIN asigna el reparto a un distribuidor regional ya confirmado el
     * pedido. Reasignar es válido mientras siga sin entregar.
     */
    @Override
    @Transactional
    public OrderSummary assignDistributor(Long id, Long distributorId) {
        if (distributorId == null) {
            throw new BusinessRuleException("Elegí un distribuidor");
        }
        OrderEntity order = orders.findById(id)
                .orElseThrow(() -> new NotFoundException("Pedido no encontrado"));
        if (!"CONFIRMED".equals(order.getStatus())) {
            throw new BusinessRuleException(
                    "Solo se asigna el reparto a pedidos confirmados");
        }
        RegionalDistributorEntity distributor = distributors.findById(distributorId)
                .orElseThrow(() -> new NotFoundException("Distribuidor no encontrado"));
        if (!distributor.isActive()) {
            throw new BusinessRuleException("El distribuidor está inactivo");
        }
        order.assignDistributor(distributor.getId());
        orders.save(order);
        return summaries.toSummaries(List.of(order)).getFirst();
    }

    /**
     * Entrega con PIN. El DISTRIBUTOR solo entrega pedidos asignados a su
     * zona; el ADMIN también puede entregar en persona. Deja el registro en
     * custody_logs (entregas y devoluciones, AGENTS.md §7).
     */
    @Override
    @Transactional
    public OrderSummary deliver(Long id, String pin, Long userId) {
        OrderEntity order = custodyReadyOrder(id, userId, "CONFIRMED");
        verifyPin(order, pin);
        List<OrderLineEntity> lines = orderLines.findByOrderIdInOrderByIdAsc(
                Collections.singletonList(order.getId()));
        // Descuenta antes de marcar la entrega: si falta stock, el 422 revierte todo.
        stockSupport.deductForDelivery(order, lines);
        order.deliver();
        orders.save(order);
        custodyLogs.save(CustodyLogEntity.delivery(
                order.getId(), order.getDistributorId(), true));
        return summaries.toSummaries(List.of(order)).getFirst();
    }

    /**
     * Devolución de un pedido entregado: el cliente devuelve la mercadería y
     * confirma con su PIN. La venta queda anulada (CANCELLED).
     */
    @Override
    @Transactional
    public OrderSummary registerReturn(Long id, String pin, Long userId) {
        OrderEntity order = custodyReadyOrder(id, userId, "DELIVERED");
        verifyPin(order, pin);
        List<OrderLineEntity> lines = orderLines.findByOrderIdInOrderByIdAsc(
                Collections.singletonList(order.getId()));
        stockSupport.restoreForReturn(order, lines);
        order.markReturned();
        orders.save(order);
        custodyLogs.save(CustodyLogEntity.returned(
                order.getId(), order.getDistributorId(), true));
        return summaries.toSummaries(List.of(order)).getFirst();
    }

    /** Reglas comunes de custodia: dueño del reparto, estado y reparto asignado. */
    private OrderEntity custodyReadyOrder(Long id, Long userId, String requiredStatus) {
        OrderEntity order = orders.findById(id)
                .orElseThrow(() -> new NotFoundException("Pedido no encontrado"));
        UserEntity user = users.findById(userId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        if ("DISTRIBUTOR".equals(user.getRole())
                && (user.getDistributorId() == null
                        || !user.getDistributorId().equals(order.getDistributorId()))) {
            throw new AccessDeniedException("El pedido no está asignado a tu zona");
        }
        if (!requiredStatus.equals(order.getStatus())) {
            throw new BusinessRuleException("CONFIRMED".equals(requiredStatus)
                    ? "Solo se entrega un pedido confirmado"
                    : "Solo se devuelve un pedido entregado");
        }
        if (order.getDistributorId() == null) {
            throw new BusinessRuleException("El pedido no tiene reparto asignado");
        }
        return order;
    }

    private void verifyPin(OrderEntity order, String pin) {
        CustomerEntity customer = customers.findById(order.getCustomerId())
                .orElseThrow(() -> new NotFoundException("Cliente no encontrado"));
        if (!StringUtils.hasText(pin)
                || !passwordEncoder.matches(pin.trim(), customer.getPinHash())) {
            throw new BusinessRuleException("PIN incorrecto");
        }
    }

    private static UUID parseUuid(String value) {
        if (!StringUtils.hasText(value)) {
            throw new BusinessRuleException("client_uuid es obligatorio");
        }
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException ex) {
            throw new BusinessRuleException("client_uuid inválido");
        }
    }
}
