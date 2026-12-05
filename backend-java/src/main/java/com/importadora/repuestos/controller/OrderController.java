package com.importadora.repuestos.controller;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.dto.DeliveryRequest;
import com.importadora.repuestos.dto.DistributorAssignRequest;
import com.importadora.repuestos.dto.OrderCreateRequest;
import com.importadora.repuestos.dto.OrderSummary;
import com.importadora.repuestos.service.OrderService;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
@PreAuthorize("hasAnyRole('CUSTOMER','ADMIN','DISTRIBUTOR')")
public class OrderController {

    private final OrderService orderService;
    private final CurrentUser currentUser;

    public OrderController(OrderService orderService, CurrentUser currentUser) {
        this.orderService = orderService;
        this.currentUser = currentUser;
    }

    /** Idempotente por client_uuid: reintentar la cola offline no duplica. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderSummary create(@RequestBody OrderCreateRequest request) {
        return orderService.create(request, currentUser.id());
    }

    @GetMapping
    public Page<OrderSummary> list(
            @RequestParam(required = false) Long customerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return orderService.list(currentUser.id(), customerId, page, size);
    }

    /**
     * Confirmación manual de ventas y muestras. El crédito se decide en
     * /api/credit-requests, no aquí (AGENTS.md §4).
     */
    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasRole('ADMIN')")
    public OrderSummary confirm(@PathVariable Long id) {
        return orderService.confirm(id);
    }

    /** Asignación manual del reparto; solo ADMIN (AGENTS.md §4). */
    @PostMapping("/{id}/distributor")
    @PreAuthorize("hasRole('ADMIN')")
    public OrderSummary assignDistributor(
            @PathVariable Long id,
            @RequestBody DistributorAssignRequest request) {
        return orderService.assignDistributor(id, request.distributorId());
    }

    /** Entrega con PIN del cliente; ADMIN o el DISTRIBUTOR asignado. */
    @PostMapping("/{id}/deliver")
    @PreAuthorize("hasAnyRole('ADMIN','DISTRIBUTOR')")
    public OrderSummary deliver(
            @PathVariable Long id,
            @RequestBody DeliveryRequest request) {
        return orderService.deliver(id, request.pin(), currentUser.id());
    }

    /** Devolución de un pedido entregado; misma autorización que entregar. */
    @PostMapping("/{id}/return")
    @PreAuthorize("hasAnyRole('ADMIN','DISTRIBUTOR')")
    public OrderSummary registerReturn(
            @PathVariable Long id,
            @RequestBody DeliveryRequest request) {
        return orderService.registerReturn(id, request.pin(), currentUser.id());
    }
}
