package com.importadora.repuestos.dto;

/** Producto maestro para roles no-ADMIN: SIN costos, tasa ni precio de venta. */
public record MasterProductResponse(
        Long id,
        String internalCode,
        String description,
        String brand,
        String compatibleVehicle,
        String referenceOem,
        boolean active) {
}
