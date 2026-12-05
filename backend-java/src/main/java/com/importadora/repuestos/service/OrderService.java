package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.OrderCreateRequest;
import com.importadora.repuestos.dto.OrderSummary;
import org.springframework.data.domain.Page;

public interface OrderService {

    OrderSummary create(OrderCreateRequest request, Long userId);

    /**
     * Lista pedidos. `customerId` solo lo honra el ADMIN; para otros roles se
     * ignora y aplica el alcance propio del usuario.
     */
    Page<OrderSummary> list(Long userId, Long customerId, int page, int size);

    OrderSummary confirm(Long id);

    OrderSummary assignDistributor(Long id, Long distributorId);

    /**
     * Entrega al cliente. El DISTRIBUTOR solo puede entregar lo que tenga
     * asignado y el PIN debe coincidir con customers.pin_hash.
     */
    OrderSummary deliver(Long id, String pin, Long userId);

    /**
     * Devolución de un pedido entregado. Exige PIN del cliente y deja el
     * pedido CANCELLED + su custody_log RETURN.
     */
    OrderSummary registerReturn(Long id, String pin, Long userId);
}
