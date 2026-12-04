package com.importadora.repuestos.dto;

import java.math.BigDecimal;

/**
 * Producto maestro con datos de compra (solo ADMIN). Los tres campos de precio
 * salen de la `supplier_reference` del `import_document` PUBLISHED mas reciente
 * y se serializan como `null` si el producto no tiene referencia vinculada.
 */
public record MasterProductAdminResponse(
        Long id,
        String internalCode,
        String description,
        String brand,
        String compatibleVehicle,
        String referenceOem,
        boolean active,
        BigDecimal costOriginalUsd,
        BigDecimal tasaCambioUsdBs,
        BigDecimal salePriceBs) {
}
