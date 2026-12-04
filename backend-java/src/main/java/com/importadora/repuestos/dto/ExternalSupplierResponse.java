package com.importadora.repuestos.dto;

public record ExternalSupplierResponse(
        Long id,
        String name,
        String country,
        boolean active) {
}
