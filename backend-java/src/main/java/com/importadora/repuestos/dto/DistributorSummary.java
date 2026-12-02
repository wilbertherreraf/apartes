package com.importadora.repuestos.dto;

/** Distribuidor regional activo; alimenta el selector de asignacion del panel. */
public record DistributorSummary(
        Long id,
        String name,
        String zone) {
}
