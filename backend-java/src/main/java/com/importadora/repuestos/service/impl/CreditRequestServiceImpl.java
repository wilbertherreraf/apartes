package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.CreditRequestSummary;
import com.importadora.repuestos.dto.OrderSummary;
import com.importadora.repuestos.entity.CreditRequestEntity;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.OrderEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.repository.CreditRequestRepository;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.OrderRepository;
import com.importadora.repuestos.service.CreditRequestService;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class CreditRequestServiceImpl implements CreditRequestService {

    private static final Set<String> STATUSES = Set.of("PENDING", "APPROVED", "REJECTED");
    private static final int MAX_PAGE_SIZE = 100;

    private final CreditRequestRepository creditRequests;
    private final OrderRepository orders;
    private final CustomerRepository customers;
    private final OrderSummaryAssembler summaries;
    private final OrderStockSupport stockSupport;

    public CreditRequestServiceImpl(
            CreditRequestRepository creditRequests,
            OrderRepository orders,
            CustomerRepository customers,
            OrderSummaryAssembler summaries,
            OrderStockSupport stockSupport) {
        this.creditRequests = creditRequests;
        this.orders = orders;
        this.customers = customers;
        this.summaries = summaries;
        this.stockSupport = stockSupport;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CreditRequestSummary> list(String status, int page, int size) {
        PageRequest pageable = PageRequest.of(
                Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE));
        String filter = normalizeStatus(status);

        Page<CreditRequestEntity> found = filter == null
                ? creditRequests.findAllByOrderByCreatedAtAsc(pageable)
                : creditRequests.findByStatusOrderByCreatedAtAsc(filter, pageable);

        List<Long> orderIds = found.getContent().stream()
                .map(CreditRequestEntity::getOrderId)
                .toList();
        List<OrderEntity> orderList = orders.findAllById(orderIds);
        Map<Long, OrderEntity> ordersById = orderList.stream()
                .collect(Collectors.toMap(OrderEntity::getId, Function.identity()));
        Map<Long, OrderSummary> summariesById = summaries.toSummaries(orderList).stream()
                .collect(Collectors.toMap(OrderSummary::id, Function.identity()));
        Map<Long, CustomerEntity> customersById = customers
                .findAllById(orderList.stream().map(OrderEntity::getCustomerId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(CustomerEntity::getId, Function.identity()));

        List<CreditRequestSummary> content = found.getContent().stream()
                .map(request -> {
                    OrderEntity order = ordersById.get(request.getOrderId());
                    CustomerEntity customer = order == null
                            ? null
                            : customersById.get(order.getCustomerId());
                    return build(request, summariesById.get(request.getOrderId()), customer);
                })
                .toList();
        return new PageImpl<>(content, pageable, found.getTotalElements());
    }

    @Override
    @Transactional
    public CreditRequestSummary approve(Long id, Long userId) {
        CreditRequestEntity request = requirePending(id);
        OrderEntity order = requirePendingOrder(request.getOrderId());

        request.approve(userId, Instant.now());
        creditRequests.save(request);
        order.confirm();
        orders.save(order);
        stockSupport.confirmReservations(order.getId());
        return toSummary(request);
    }

    @Override
    @Transactional
    public CreditRequestSummary reject(Long id, String reason, Long userId) {
        if (!StringUtils.hasText(reason)) {
            throw new BusinessRuleException("El motivo de rechazo es obligatorio");
        }
        CreditRequestEntity request = requirePending(id);
        OrderEntity order = requirePendingOrder(request.getOrderId());

        request.reject(reason.trim());
        creditRequests.save(request);
        order.cancel();
        orders.save(order);
        stockSupport.cancelReservations(order.getId());
        return toSummary(request);
    }

    private CreditRequestEntity requirePending(Long id) {
        CreditRequestEntity request = creditRequests.findById(id)
                .orElseThrow(() -> new NotFoundException("Solicitud de crédito no encontrada"));
        if (!"PENDING".equals(request.getStatus())) {
            throw new BusinessRuleException("La solicitud ya fue aprobada o rechazada");
        }
        return request;
    }

    private OrderEntity requirePendingOrder(Long orderId) {
        OrderEntity order = orders.findById(orderId)
                .orElseThrow(() -> new NotFoundException("Pedido no encontrado"));
        if (!"PENDING".equals(order.getStatus())) {
            throw new BusinessRuleException("El pedido ya no está pendiente");
        }
        return order;
    }

    private CreditRequestSummary toSummary(CreditRequestEntity request) {
        OrderEntity order = orders.findById(request.getOrderId())
                .orElseThrow(() -> new NotFoundException("Pedido no encontrado"));
        OrderSummary orderSummary = summaries.toSummaries(List.of(order)).getFirst();
        CustomerEntity customer = customers.findById(order.getCustomerId()).orElse(null);
        return build(request, orderSummary, customer);
    }

    private static CreditRequestSummary build(
            CreditRequestEntity request,
            OrderSummary order,
            CustomerEntity customer) {
        return new CreditRequestSummary(
                request.getId(),
                request.getStatus(),
                request.getRejectionReason(),
                request.getApprovedBy(),
                request.getApprovalDate(),
                request.getCreatedAt(),
                customer == null ? null : customer.getId(),
                customer == null ? null : customer.getOwnerName(),
                customer == null ? null : customer.getInformativeCreditLimit(),
                customer == null ? null : customer.getCurrentBalance(),
                order);
    }

    private static String normalizeStatus(String status) {
        if (!StringUtils.hasText(status)) {
            return null;
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(normalized)) {
            throw new BusinessRuleException("Estado de crédito inválido: " + status);
        }
        return normalized;
    }
}
