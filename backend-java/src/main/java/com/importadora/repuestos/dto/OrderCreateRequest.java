package com.importadora.repuestos.dto;

import java.util.List;

/**
 * @param clientUuid UUID generado en el movil: hace el POST idempotente.
 * @param type       SALE | CREDIT | SAMPLE (por defecto SALE).
 */
public record OrderCreateRequest(
        String clientUuid,
        String type,
        List<OrderLineRequest> lines) {
}
