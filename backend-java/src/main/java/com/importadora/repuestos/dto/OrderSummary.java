package com.importadora.repuestos.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * @param customerName    nombre de la tienda: el panel muestra pedidos de todos
 *                        los clientes y necesita saber de quién es cada uno.
 * @param distributorName null hasta que el ADMIN asigna el pedido.
 */
public record OrderSummary(
        Long id,
        String customerName,
        Long distributorId,
        String distributorName,
        String clientUuid,
        String type,
        String status,
        BigDecimal totalBs,
        Instant createdAt,
        List<OrderLineView> lines) {
}
